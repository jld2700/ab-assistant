# Plan 校验器（Plan Validator）技术方案（Draft）

## 1. 背景与目标

Planner 的输出是 LLM 生成的 JSON Plan。即使 prompt 写得很严谨，LLM 仍然会出现：
- **漏用工具**：用户明确要求“用 web / 用某个 tool”，Plan 仍然只有 `GENERATE`。
- **工具参数不完整**：toolArgs 缺字段/类型不对。
- **字段不一致**：`complexityScore` 与 steps 类型不匹配、`cognitiveStrategy` 与 steps 形状不匹配等。

因此需要一个 **小而硬** 的 Plan 校验器：用确定性规则把“项目级约束”变成可验证的 gate，并在失败时触发 replan 或降级。

目标：
- 保证 Plan **可执行**（结构合法、工具可用、参数可解析）。
- 保证 Plan **符合策略约束**（例如：有 TOOL 时 `complexityScore >= 0.5`）。
- 对“显式工具意图”做到 **强一致**（用户要求用 web，就必须规划 TOOL 或 ASK_USER 补参数）。
- 侵入性低：尽量只改 PlannerService 入口，不影响 Executor/Workflow。

非目标（v1 不做）：
- 不评估回答质量/事实正确性（那是执行结果与 Memory/RAG 的问题）。
- 不做复杂的语义理解/分类器（先用轻量规则 + replan 兜底）。

## 2. 放置位置与调用链

建议在 `PlannerService.plan(...)` 内部执行校验：

1) `Plan plan = llmPlanner.plan(...)`
2) `PlanValidationResult r = planValidator.validate(plan, requestSignals)`
3) `if (r.valid) return plan`
4) `else` 触发 replan（最多 N 次），仍失败则降级为“明确告知无法执行工具/缺参数”的 Plan（或直接抛 502，根据产品策略）。

requestSignals 最少包含：
- `userQuery`
- `sessionId`
- `availableTools`（来自 ToolRegistry）
- `toolSchemasJson`（可选）
- `contextSummary`（可选，来自 MemoryService.enrichContext）

## 3. 核心接口（建议）

### 3.1 PlanValidator

```java
public interface PlanValidator {
  PlanValidationResult validate(Plan plan, PlanValidationInput input);
}
```

`PlanValidationInput`（建议字段）：
- `String userQuery`
- `String sessionId`
- `List<String> availableTools`
- `Map<String, Object> context`（可选）
- `ToolRequirement toolRequirement`（见下文）

### 3.2 PlanValidationResult

- `boolean valid`
- `List<PlanValidationError> errors`
- `String normalizedHint`（给 replan 用的一段简短指令，例如 “User explicitly requested web_search; you MUST include TOOL(web_search) ...”）

### 3.3 ToolRequirement（关键）

这是一个确定性的“工具需求信号”，用于校验与 replan 约束：
- `REQUIRED`：必须用工具（或先 ASK_USER 补参数后用工具）
- `OPTIONAL`：可用可不用
- `FORBIDDEN`：不能用工具（例如安全策略/离线模式）

生成方式（v1 轻量规则即可）：
- `REQUIRED`：
  - 用户明确要求：包含 “用web/用网页/搜索/查一下/用 web_search/用 tavily” 等关键词
  - 或问题天然时效性：天气/新闻/股价/“现在/最新/今天/明天/实时” 等
- `FORBIDDEN`：通过配置或上层传入（例如某些环境禁止外网）
- 其他默认 `OPTIONAL`

## 4. 校验规则集（v1 建议）

> 规则要“可解释 + 可修复”，输出成 errors 让 replan 有明确方向。

### 4.1 结构合法性（必做）
- Plan 必填字段存在：`id/goal/complexityScore/confidence/cognitiveStrategy/executionStrategy/assumptions/steps/stopCondition`
- `steps` 非空
- `stepId` 唯一
- `dependsOn` 引用的 stepId 必须存在
- `type` ∈ `{TOOL, ASK_USER, GENERATE}`

### 4.2 工具合法性（必做）
- 若存在 `TOOL` step：
  - `toolName` 必填且必须在 `availableTools` 内
  - `toolArgs` 必须是 JSON object
  - 若有 schema：对 `toolArgs` 做最小 schema 校验（仅 required 字段 + 类型）

### 4.3 策略一致性（推荐）
- 若存在任何 `TOOL` step：`complexityScore >= 0.5`
- 若 `cognitiveStrategy == DIRECT_ANSWER`：不允许出现 `TOOL/ASK_USER`（只允许 1 个 `GENERATE`）
- 若 `cognitiveStrategy == SINGLE_ACTION`：建议形状为 `TOOL -> GENERATE`（可允许少量容错，但至少要有 TOOL）
- 若 `cognitiveStrategy == MULTI_STEP`：允许多步，允许 ASK_USER/多 TOOL

### 4.4 显式工具意图一致性（关键）
- 若 `toolRequirement == REQUIRED`：
  - Plan 必须包含 `TOOL` step（优先是 `web_search`）；
  - 或包含 `ASK_USER`（例如天气缺城市/时间）并在后续有 TOOL（`ASK_USER -> TOOL -> GENERATE`）
- 如果 tools 不可用（例如 tool 列表里没有 `web_search`），则 Plan 必须降级为 `ASK_USER` 或 `GENERATE` 明确解释“当前无法执行 web_search”，避免含糊其辞。

### 4.5 规模/安全上限（可选）
- steps 上限（例如 8）
- toolArgs 字符串长度上限（防止 prompt 注入型超长参数）

## 5. Replan 策略（v1 建议）

### 5.1 什么时候 replan
- 校验失败且错误属于 “可修复类”，例如：
  - 缺少 TOOL（但 toolRequirement=REQUIRED）
  - toolName 不在 availableTools
  - toolArgs 缺 required 字段
  - cognitiveStrategy 与 steps 形状冲突

### 5.2 怎么 replan（最小侵入）
在第二次规划时，把“错误清单 + 强约束提示”注入到 planner prompt 的 `Constraints` 或 `Context content` 中：
- `VALIDATION_ERRORS: [...]`
- `MUST_FIX: ...`（来自 `normalizedHint`）
- `PREVIOUS_PLAN: {...}`（可选，便于模型做 patch）

并设置最大次数：
- `planner.validation.maxAttempts = 2`（建议默认 2，最多 3）

### 5.3 仍失败时的降级
两种可选策略（二选一，建议先选 A）：
- A. 返回一个“可执行但保守”的 Plan：`ASK_USER`（补参数/告知缺少权限/要求启用工具） + `GENERATE`
- B. 直接抛出 502/BadGateway（让上层把错误暴露给 UI）

## 6. 可观测性与 EventLog（建议）

为避免侵入 SSE（UI 只看精简事件），校验器的日志优先进入 EventLog：
- 记录：`plan_validation_failed`（包含 errors、attempt、workflowId/sessionId）
- 记录：`plan_validation_replanned`（包含 normalizedHint、attempt）

这样 sessions 面板可以回放“为什么 replan、replan 修了什么”。

## 7. 配置项（建议）

```yml
planner:
  validation:
    enabled: true
    maxAttempts: 2
    toolRequirement:
      forceOnExplicitUserRequest: true
      timeSensitiveKeywords: ["天气","新闻","股价","实时","最新","今天","明天","现在"]
```

## 8. 测试建议（v1）

- 单元测试：给定输入 userQuery 与 plan JSON，断言校验结果（valid/errors）
- 回归测试：覆盖
  - “帮我用 web 看下天气”（缺城市 -> 期望 ASK_USER + TOOL）
  - “用 web_search 搜索 X”（必须 TOOL）
  - 普通知识问答（不需要 TOOL）
  - TOOL schema 缺字段（必须 replan 或报错）
