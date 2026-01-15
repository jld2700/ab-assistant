# Phase 2：用 Temporal 实现 Planning 执行状态机（调研 + 方案）

本文档目标：评估是否用 Temporal 来承载“计划执行状态机”（Executor），并给出下一阶段的落地拆解（最小闭环 → 可迭代增强）。

## Decisions（你已确认的约束）

- `/chat`：先做同步的流式输出（Streaming，SSE 事件流）
- 多轮：仍然调用 `/chat`（而不是 `/chat/continue`）
- 工具：不允许副作用（只读/查询类工具）
- 结果存储：必须保留一份原始数据（raw）；摘要/引用可在 workflow 执行中生成（必要时做压缩）
- Temporal：作为长期基础设施（会部署/运维）

## Current Implementation Snapshot（当前实现快照）

- 执行入口（SSE）：`POST /chat`（或 `/chat/stream`）→ Temporal workflow，事件流包含 `PLAN_CREATED/TOOL_RESULT/NEED_USER_INPUT/COMPLETED`（最终答案在 `COMPLETED.payload.answer`）
- 规划入口（JSON）：`POST /planner/plan` → 仅返回 Plan（用于调试/可视化）
- 多轮续跑：同一个 `sessionId` 绑定 `workflowId=chat-{sessionId}`；再次调用 `/chat` 时不会新建 workflow，而是 signal `userReply(...)` 继续跑

## 0. 结论先行（建议）

如果你明确会遇到以下任一情况，Temporal 很适合做 Executor：
- 需要 **长时间运行/可中断恢复** 的对话（ASK_USER 后挂起，等用户补充再继续）
- 工具调用会失败且希望 **标准化重试/超时/降级**，并且要可观测、可回放
- 将来要做多实例扩容、任务排队、隔离不同 tool 的资源与并发

如果你当前目标是“本机单进程 MVP，快速打通链路”，Temporal 的引入成本（额外服务、心智模型、异步 API 形态）会让复杂度显著上升。可以先做一个轻量 Executor（内存 FSM）再迁移到 Temporal；但如果你已经确定要做“可恢复的 ASK_USER + 工具重试”，直接 Temporal 能少走弯路。

## 0.1 我之前说的“异步”指什么？

这里的“异步”不是指“模型不流式输出”，而是指 HTTP 交互形态：

- 同步（sync）：`POST /chat`（SSE）一直保持连接，直到有最终结果/需要用户输入/超时。
- 异步（async）：`POST /chat` 很快返回一个 `workflowId`（或 traceId）和当前状态；客户端通过轮询/查询（或 WebSocket/SSE）再拿最终结果；用户补充信息通过 signal/update 继续跑。

你现在明确要“同步的流式输出”，所以 Phase 2 需要重点解决：Temporal workflow/activities 的执行过程，如何把“中间进度/模型 token/工具结果”持续地推给同一个 `/chat` HTTP 连接（SSE）。

## 1. Temporal 能替你解决什么（对 Executor 的价值）

Executor 需要的能力与 Temporal 的映射：
- **状态机持久化**：Workflow state 本身就是持久化状态机
- **失败重试/超时**：Activity 的 retry policy / timeout
- **长等待（ASK_USER）**：Workflow 可以 `await` signal（用户回复），不占线程
- **幂等与一致性**：Workflow 重放（replay）要求“确定性”，逼你把副作用放到 Activity
- **可观测性**：workflowId、runId、history、metrics 统一
- **扩容**：Worker 横向扩展，task queue 隔离

## 2. 适配你当前的 Planning 数据结构

你现有的 Plan（见 `docs/agent-planning.md`）已经适合落到 workflow state：
- `Plan`（planId、steps、stopCondition、scores）
- 当前执行指针（stepIndex 或 nextStepId）
- `observations[]`（建议存“摘要 + citations”，避免大对象）
- `toolCalls[]`（记录 name/args/status/latency/error）

关键约束（Temporal 工作流确定性）：
- Workflow 代码里不能直接做网络/随机/时间获取等副作用；这些都必须放到 Activity（工具调用、LLM 调用、web_search、kb_search 等）。

## 3. 推荐的工作流设计（最小可落地）

### 3.1 Workflow：`ChatWorkflow`

职责：把一次对话请求推进到“可返回结果”的状态。

建议输入：
- `sessionId`
- `message`
- `context`（你现在的 `Map`，建议先序列化成 JSON string 或作为 Map 传入）
- `metadata`

建议输出：
- `plan`（原始 Plan）
- `status`：`COMPLETED | NEED_USER_INPUT | FAILED`
- `answer`（若已完成）
- `question`（若需要用户补充）
- `trace`：`workflowId/runId`
- `toolCalls/observations`（MVP 可以先返回空或简化）

### 3.2 Activity：`PlannerActivity`

调用你现有的 LLM Planner（`LlmPlanner`）生成 `Plan`：
- 入参：`userQuery + context + availableTools + schemas`
- 出参：`Plan`

重试策略（建议）：
- planner 失败可重试 1~2 次（可能是网络/临时 5xx）
- 解析失败（invalid plan）可以不重试或用“repair prompt”再试 1 次

### 3.3 Activity：`ToolActivity`

执行 `PlanStep.type=TOOL`：
- 入参：`toolName + toolArgs + toolContext`
- 出参：`ToolResult`（建议含 `summary`、`raw`（可选）、`citations`）

重试策略：
- `web_search/kb_search` 可设置较短超时 + 重试
- 非幂等工具（未来可能有“变更系统状态”的工具）必须显式声明幂等性/禁重试/使用 idempotency key

### 3.4 `ASK_USER` 如何做成“可恢复”

当执行到 `ASK_USER` step：
- workflow 输出 `NEED_USER_INPUT` + question
- workflow 进入等待：`Workflow.await(() -> inputReceived)`
- controller 提供一个接口：`POST /chat/continue`，通过 Temporal signal 把用户补充信息塞回 workflow
- workflow 收到 signal 后继续执行后续步骤

这个模式是 Temporal 的强项，也是你手写 FSM 最容易复杂化的地方。

## 4. API 形态：同步还是异步？

Temporal 更自然的形态是异步：
- `POST /chat`：启动/复用 workflow，返回 `workflowId`（或 traceId）+ 当前状态
- `GET /chat/{workflowId}`：查询当前状态（Temporal query）
- `POST /chat/{workflowId}/signal`：用户补充信息（Temporal signal）

但你也可以保持同步 API（MVP）：
- `POST /chat` 内部 start workflow 并 `getResult(timeout)` 等待一小段时间
- 若超时或需要 ASK_USER，则返回 `202` 或返回 `NEED_USER_INPUT`

## 4.1 在“同步流式 /chat”下，Temporal 怎么配合？

Temporal 适合“状态机 + 可恢复”，但**不天然提供 token 级别的流式传输**。要实现“同步流式 /chat”，一般有两种工程方案：

1) **SSE 连接只承载“事件流（step events）”，token 先不做**
- workflow 在关键节点通过 `Workflow.signalExternalWorkflow`/activity result 产生事件（例如 STEP_STARTED/TOOL_FINISHED/GENERATE_STARTED/COMPLETED）
- API 层把事件按 SSE 推给客户端
- 优点：实现快、确定性强
- 缺点：不是 token-by-token 的 LLM streaming

2) **token streaming（更复杂，后续再上）**
- 让 LLM 调用 Activity 产生 token 流（例如通过 HTTP chunk + Activity heartbeat 把增量写到“临时存储”）
- workflow 通过 query 读取最新增量，API 层轮询 query 并 SSE 推送
- 或者 API 层订阅一个外部 channel（Redis pubsub/内存队列）由 Activity 直接 push 增量

建议路径：先做方案 1（事件流），把 Temporal 执行闭环跑起来；再逐步演进到 token streaming。

## 5. 引入 Temporal 的工程成本（你需要准备什么）

### 5.1 依赖与版本

Temporal Java SDK：`io.temporal:temporal-sdk`（当前最新版本线在 `1.32.x`，见 Maven Central）。

Spring Boot 集成：
- 可以用 `temporal-spring-boot-starter`（稳定版已有 `1.32.x`）
- 也可以不用 starter，自己写 `@Configuration` 启动 Worker（更“可控”，但样板更多）

你当前项目是 Spring Boot `2.7.18` + Java `8`；引入前建议先用最小 demo 编译跑通，再决定是否上 starter（starter 往往对 Spring Boot 版本敏感）。

### 5.2 基础设施

你需要一个 Temporal Server（本地可以 docker compose 启动），并配置：
- namespace
- task queue
- Temporal Web UI（可选但强烈建议）

本仓库建议用 `docker-compose.temporal.yml` 启动本地 Temporal + Web UI（见 `docs/temporal-local.md`）。

## 6. 下一步落地拆解（建议按 3 个里程碑走）

### Milestone A：Temporal 最小闭环（1~2 天）

- 接入 Temporal（SDK/Starter 二选一）
- 实现 `ChatWorkflow`（只做线性执行：PLAN -> TOOL* -> GENERATE）
- 工具 Activity 先做最小实现（例如 `web_search`），并把 raw 结果落盘（MVP 用文件即可）
- API：`POST /chat`（或 `/chat/stream`）用 SSE 输出“事件流”（并返回 workflowId/runId）；Plan-only 单独用 `POST /planner/plan`

验收：能在 UI 里看到 workflow history；能稳定重试/超时；服务重启后 workflow 不丢。

### Milestone B：ASK_USER 可恢复（2~3 天）

- 遇到 `ASK_USER` step 时 workflow 挂起等待 signal
- 新增 `POST /chat/{workflowId}/signal`（或 `/chat/continue`）把用户补充写入 workflow
- workflow 继续执行后续 TOOL/GENERATE

验收：用户补充信息后能续跑，且可跨进程重启恢复。

### Milestone C：执行可观测 + EventLog（2~3 天）

- 标准化 `ToolCall/Observation` 结构（最小字段）
- 返回 response 里带 `traceId/workflowId/runId` + toolCalls 摘要
- 为 tool failures 定义分级：retryable/fatal/need-clarify

补充：EventLog
- 把执行过程写入 EventLog（JSONL：`data/executions/{workflowId}.jsonl`），用于排查、复盘与后续能力演进（例如工具/上下文变化可视化）
- Web UI：`GET /debug/event-logs`（可筛选类型/搜索/自动刷新）

## 7. 需要你现在定的 5 个问题（否则 Temporal 方案会反复返工）

1. `/chat` 是否允许异步（返回 workflowId）？还是必须同步返回 answer？
2. ASK_USER 的交互协议：是“原接口多轮继续调用 `/chat`”，还是单独 `/chat/continue`？
3. 工具调用是否允许有“副作用”（改配置/开关/重启）？如果未来有，必须设计幂等与权限边界。
4. 结果存储：tool raw 输出是否落库？还是只存摘要 + 引用（推荐）。
5. Temporal 是否允许作为长期基础设施（部署、运维、权限）？如果不确定，先做内存 FSM 也合理。

你目前的答案（落地约束）：
1) `/chat` 同步流式（先事件流，后 token 流）
2) 多轮仍调用 `/chat`（需要设计 workflowId 的复用/查找策略：sessionId -> workflowId）
3) 工具不允许副作用（Activity 重试更安全）
4) 必须存 raw（建议把 raw 落到外部存储/DB，workflow 只存引用，避免 history 膨胀）
5) Temporal 作为长期基础设施（可以直接按 Temporal 形态设计 API 与部署）
补充（多轮仍走 `/chat/stream` 的实现要点）：
- 同一个 `sessionId` 绑定同一个 `workflowId`（例如：`chat-{sessionId}`）
- 第一次请求：启动 workflow 并开始 SSE 推送事件
- 遇到 `ASK_USER`：workflow 不结束，进入 `await(signal)` 等待用户输入；SSE 连接可以结束（前端拿到 question）
- 用户回复仍走 `/chat/stream`：服务端不再 start 新 workflow，而是对同一个 `workflowId` 发送 signal（userReply）并重新建立 SSE 连接继续推送
