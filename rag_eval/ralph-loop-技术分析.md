# Ralph-Loop 技术原理与架构分析

> **Ralph-Loop** 是一个自引用工作循环（Self-Referential Work Loop），持续迭代直到任务完成并通过架构师验证。

---

## 目录

- [一、核心概念](#一核心概念)
- [二、技术架构](#二技术架构)
- [三、核心实现分析](#三核心实现分析)
- [四、关键实现代码片段](#四关键实现代码片段)
- [五、完整工作流程](#五完整工作流程)
- [六、与 Ultrawork 的集成](#六与-ultrawork-的集成)
- [七、状态文件结构](#七状态文件结构)
- [八、文件路径索引](#八文件路径索引)

---

## 一、核心概念

**命名来源**: 源自《辛德勒的名单》中 Ralph 这个角色——"一直工作到任务完成"。

**核心特性**:
- **自引用循环**: 持续迭代直到检测到完成承诺
- **架构师验证**: 完成声明必须通过 Architect Agent 验证
- **PRD 模式**: 支持结构化任务分解（用户故事）
- **记忆持久化**: Progress 系统记录模式和经验
- **自动并行**: 集成 Ultrawork 实现最大并行执行

---

## 二、技术架构

### 2.1 整体架构图

```
┌─────────────────────────────────────────────────────────────────┐
│                     Claude Code 主会话                           │
│                   (触发 ralph skill)                            │
└───────────────────────────────┬─────────────────────────────────┘
                                │
                                ▼
┌─────────────────────────────────────────────────────────────────┐
│                   Ralph Hook (loop.ts)                          │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │                    State Management                       │  │
│  │  • ralph-state.json (.omc/)                               │  │
│  │  • iteration, max_iterations, active, prompt             │  │
│  └──────────────────────────────────────────────────────────┘  │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │                   Completion Detection                   │  │
│  │  • 扫描 transcript.md 寻找 <promise>TASK_COMPLETE</promise> │  │
│  │  • 支持自定义 promise 短语                                 │  │
│  └──────────────────────────────────────────────────────────┘  │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │                 Ultrawork Integration                     │  │
│  │  • 自动激活 Ultrawork 并行执行                            │  │
│  │  • linked_ultrawork 标志                                  │  │
│  └──────────────────────────────────────────────────────────┘  │
└───────────────────────────────┬─────────────────────────────────┘
                                │
        ┌───────────────────────┼───────────────────────┐
        ▼                       ▼                       ▼
┌──────────────┐      ┌──────────────┐      ┌──────────────┐
│  PRD 模块     │      │  Progress    │      │  Verifier    │
│  (prd.ts)    │      │  (progress)  │      │ (verifier)   │
├──────────────┤      ├──────────────┤      ├──────────────┤
│ prd.json     │      │ progress.txt │      │ ralph-verif. │
│ 结构化任务    │      │ 记忆持久化   │      │ 验证状态      │
└──────────────┘      └──────────────┘      └──────────────┘
```

### 2.2 核心组件

| 模块 | 文件 | 职责 |
|------|------|------|
| **Loop Control** | `loop.ts` | 状态管理、迭代控制、完成检测 |
| **PRD Support** | `prd.ts` | 产品需求文档、用户故事管理 |
| **Progress Log** | `progress.ts` | 迭代记忆持久化、模式学习 |
| **Verifier** | `verifier.ts` | 架构师验证流程 |
| **HUD Element** | `ralph.ts` | 状态栏显示迭代进度 |

### 2.3 Hook 导出结构

```typescript
// index.ts - 统一导出
export {
  // State management
  readRalphState,
  writeRalphState,
  clearRalphState,
  incrementRalphIteration,

  // Loop control
  createRalphLoopHook,
  detectCompletionPromise,

  // PRD integration
  hasPrd,
  getPrdCompletionStatus,
  getRalphContext,

  // Progress
  readProgress,
  appendProgress,
  addPattern,

  // Verifier
  startVerification,
  recordArchitectFeedback,
  detectArchitectApproval
} from './loop.js';
```

---

## 三、核心实现分析

### 3.1 状态管理 (loop.ts)

**状态结构** `RalphLoopState`:

```typescript
interface RalphLoopState {
  /** 循环是否激活 */
  active: boolean;
  /** 当前迭代次数 */
  iteration: number;
  /** 最大迭代次数 (默认 10) */
  max_iterations: number;
  /** 完成承诺短语 */
  completion_promise: string;
  /** 开始时间 */
  started_at: string;
  /** 原始任务 */
  prompt: string;
  /** 会话 ID */
  session_id?: string;
  /** PRD 模式 */
  prd_mode?: boolean;
  /** 当前用户故事 ID */
  current_story_id?: string;
  /** 是否自动激活 Ultrawork */
  linked_ultrawork?: boolean;
}
```

**状态文件位置**: `.omc/ralph-state.json`

**核心操作**:

| 操作 | 函数 | 说明 |
|------|------|------|
| 读取 | `readRalphState(dir)` | 从磁盘读取状态 |
| 写入 | `writeRalphState(dir, state)` | 持久化状态 |
| 清除 | `clearRalphState(dir)` | 删除状态文件 |
| 增量 | `incrementRalphIteration(dir)` | iteration += 1 |

### 3.2 完成检测机制

**核心函数**: `detectCompletionPromise()`

```typescript
export function detectCompletionPromise(
  sessionId: string,
  promise: string
): boolean {
  const claudeDir = join(homedir(), '.claude');
  const possiblePaths = [
    join(claudeDir, 'sessions', sessionId, 'transcript.md'),
    join(claudeDir, 'sessions', sessionId, 'messages.json'),
    join(claudeDir, 'transcripts', `${sessionId}.md`)
  ];

  for (const transcriptPath of possiblePaths) {
    if (existsSync(transcriptPath)) {
      const content = readFileSync(transcriptPath, 'utf-8');
      // 正则检测 <promise>TASK_COMPLETE</promise>
      const pattern = new RegExp(
        `<promise>\\s*${escapeRegex(promise)}\\s*</promise>`,
        'is'
      );
      if (pattern.test(content)) {
        return true;
      }
    }
  }

  return false;
}
```

**检测流程**:
1. 每次迭代后扫描会话记录
2. 查找 `<promise>TASK_COMPLETE</promise>` 标签
3. 如果检测到 → 进入架构师验证
4. 如果架构师批准 → 真正完成

### 3.3 PRD 模式 (prd.ts)

**PRD 结构** `prd.json`:

```json
{
  "project": "项目名称",
  "branchName": "ralph/feature-name",
  "description": "功能描述",
  "userStories": [
    {
      "id": "US-001",
      "title": "简短标题",
      "description": "作为用户，我想要...以便...",
      "acceptanceCriteria": [
        "验收标准1",
        "Typecheck passes",
        "Tests pass"
      ],
      "priority": 1,
      "passes": false,
      "notes": "可选的实现笔记"
    }
  ]
}
```

**PRD 状态** `PRDStatus`:

```typescript
interface PRDStatus {
  total: number;           // 总故事数
  completed: number;       // 已完成 (passes: true)
  pending: number;         // 待处理 (passes: false)
  allComplete: boolean;    // 全部完成
  nextStory: UserStory;    // 下一个要做的故事
  incompleteIds: string[]; // 未完成的故事 ID 列表
}
```

**PRD 模式完成条件**:
- 所有 `userStories[i].passes === true`
- 触发 `<promise>DONE</promise>`

### 3.4 Progress 记忆系统 (progress.ts)

**文件**: `.omc/progress.txt`

```
# Ralph Progress Log
Started: 2025-01-25T10:30:00Z

## Codebase Patterns
- 错误处理模式：使用 try-catch 包裹所有外部 API 调用
- 状态管理模式：使用 Context API 管理全局状态
- 组件复用模式：抽离通用逻辑到自定义 Hook

---

## [2025-01-25 14:30] - US-001

**What was implemented:**
- 创建了 TodoItem 组件
- 实现了添加/删除/切换完成状态功能

**Files changed:**
- src/components/TodoItem.tsx
- src/hooks/useTodos.ts

**Learnings for future iterations:**
- React 18 的 useTransition 可以优化列表更新
- TypeScript 泛型约束可以提高类型安全

---

## [2025-01-25 16:45] - US-002

**What was implemented:**
- 实现了本地存储持久化
- 添加了数据导入/导出功能

**Files changed:**
- src/utils/storage.ts
- src/App.tsx

**Learnings for future iterations:**
- localStorage 有 5MB 限制，大数据需要 IndexedDB
- JSON 序列化循环引用需要特殊处理

---
```

**数据结构**:

```typescript
interface ProgressEntry {
  timestamp: string;       // ISO 时间戳
  storyId: string;         // 故事 ID (如 "US-001")
  implementation: string[]; // 实现内容列表
  filesChanged: string[];  // 修改的文件
  learnings: string[];     // 学习经验
}

interface CodebasePattern {
  pattern: string;         // 模式描述
  discoveredAt?: string;   // 发现时间
}

interface ProgressLog {
  patterns: CodebasePattern[];  // 代码库模式
  entries: ProgressEntry[];     // 进度条目
  startedAt: string;            // 开始时间
}
```

**功能**:
- **模式学习**: 记录代码库中发现的模式
- **迭代记忆**: 保留每次迭代的实现和学习
- **上下文注入**: 下次迭代时自动注入这些上下文

### 3.5 架构师验证 (verifier.ts)

**验证状态** `VerificationState`:

```typescript
interface VerificationState {
  pending: boolean;                    // 验证是否进行中
  completion_claim: string;            // 完成声明
  verification_attempts: number;       // 验证尝试次数
  max_verification_attempts: number;   // 最大尝试次数 (默认 3)
  architect_feedback?: string;         // 架构师反馈
  architect_approved?: boolean;        // 是否批准
  requested_at: string;                // 请求时间
  original_task: string;               // 原始任务
}
```

**验证流程图**:

```
1. Agent 声称完成 → 输出 <promise>TASK_COMPLETE</promise>
                      ↓
2. Hook 检测到 → 触发验证模式
                      ↓
3. 调用 Architect Agent → Task(subagent_type="architect", model="opus")
                      ↓
4. Architect 评估:
   ✓ 所有需求都满足了吗？
   ✓ 实现是否完整（非部分）？
   ✓ 有无明显的 bug？
   ✓ 代码是否编译通过？
   ✓ 测试是否通过？
                      ↓
         ┌─────────────────────┴─────────────────────┐
         ↓                                           ↓
      [批准]                                     [拒绝]
         ↓                                           ↓
  输出                                         记录反馈
  <architect-approved>                           继续迭代
  VERIFIED_COMPLETE                             (最多 3 次)
         ↓                                           ↓
    [真正完成]                                再次尝试完成
```

**检测函数**:

```typescript
// 检测架构师批准
export function detectArchitectApproval(text: string): boolean {
  return /<architect-approved>.*?VERIFIED_COMPLETE.*?<\/architect-approved>/is.test(text);
}

// 检测架构师拒绝
export function detectArchitectRejection(text: string): {
  rejected: boolean;
  feedback: string;
} {
  const rejectionPatterns = [
    /architect.*?(rejected|found issues|not complete)/i,
    /issues? (found|identified|detected)/i,
    /not yet complete/i,
    /missing.*?(implementation|feature)/i
  ];

  for (const pattern of rejectionPatterns) {
    if (pattern.test(text)) {
      return { rejected: true, feedback: "提取的反馈内容" };
    }
  }
  return { rejected: false, feedback: '' };
}
```

---

## 四、关键实现代码片段

### 4.1 启动 Ralph Loop

```typescript
// loop.ts: createRalphLoopHook()
const startLoop = (
  sessionId: string,
  prompt: string,
  options?: RalphLoopOptions
): boolean => {
  // 互斥检查：不能与 UltraQA 同时运行
  if (isUltraQAActive(directory)) {
    console.error('Cannot start Ralph Loop while UltraQA is active.');
    return false;
  }

  const enableUltrawork = !options?.disableUltrawork;
  const now = new Date().toISOString();

  const state: RalphLoopState = {
    active: true,
    iteration: 1,
    max_iterations: options?.maxIterations ?? 10,
    completion_promise: options?.completionPromise ?? 'TASK_COMPLETE',
    started_at: now,
    prompt,
    session_id: sessionId,
    linked_ultrawork: enableUltrawork
  };

  // 写入 Ralph 状态
  writeRalphState(directory, state);

  // 自动激活 Ultrawork（如果启用）
  if (enableUltrawork) {
    const ultraworkState: UltraworkState = {
      active: true,
      reinforcement_count: 0,
      original_prompt: prompt,
      started_at: now,
      last_checked_at: now,
      linked_to_ralph: true  // 标记为 Ralph 关联
    };
    writeUltraworkState(ultraworkState, directory);
  }

  return true;
};
```

### 4.2 上下文注入

```typescript
// loop.ts: getRalphContext()
export function getRalphContext(directory: string): string {
  const parts: string[] = [];

  // 1. 进度上下文（模式、学习、最近进度）
  const progressContext = getProgressContext(directory);
  if (progressContext) {
    parts.push(progressContext);
  }

  // 2. 当前用户故事（来自 PRD）
  const prdStatus = getPrdCompletionStatus(directory);
  if (prdStatus.hasPrd && prdStatus.nextStory) {
    parts.push(formatNextStoryPrompt(prdStatus.nextStory));
  }

  // 3. PRD 状态摘要
  if (prdStatus.status) {
    parts.push(`<prd-status>\n${formatPrdStatus(prdStatus.status)}\n</prd-status>\n`);
  }

  return parts.join('\n');
}
```

**注入的上下文格式**:

```xml
<codebase-patterns>

## Known Patterns from Previous Iterations

- 错误处理：使用 try-catch 包裹所有外部 API 调用
- 状态管理：使用 Context API 管理全局状态

</codebase-patterns>

<learnings>

## Learnings from Previous Iterations

- React 18 的 useTransition 可以优化列表更新
- TypeScript 泛型约束可以提高类型安全

</learnings>

<current-story>

## Current Story: US-001 - 实现待办事项列表

作为用户，我想要添加、查看、删除待办事项，以便管理我的任务。

**Acceptance Criteria:**
1. 可以添加新的待办事项
2. 可以标记待办事项为完成/未完成
3. 可以删除待办事项
4. Typecheck passes

**Instructions:**
1. Implement this story completely
2. Verify ALL acceptance criteria are met
3. Run quality checks (tests, typecheck, lint)
4. When complete, mark story as passes: true in prd.json

</current-story>

<prd-status>
[PRD Status: 0/3 stories complete]
Remaining: US-001, US-002, US-003
Next story: US-001 - 实现待办事项列表
</prd-status>
```

### 4.3 HUD 状态显示

```typescript
// ralph.ts: renderRalph()
export function renderRalph(
  state: RalphStateForHud | null,
  thresholds: HudThresholds
): string | null {
  if (!state?.active) {
    return null;
  }

  const { iteration, maxIterations } = state;
  const warningThreshold = thresholds.ralphWarning;
  const criticalThreshold = Math.floor(maxIterations * 0.9);

  let color: string;
  if (iteration >= criticalThreshold) {
    color = RED;      // 接近上限 (≥90%)
  } else if (iteration >= warningThreshold) {
    color = YELLOW;   // 警告
  } else {
    color = GREEN;    // 正常
  }

  return `ralph:${color}${iteration}/${maxIterations}${RESET}`;
}
```

**显示效果**:
- 正常: `ralph:3/10` (绿色)
- 警告: `ralph:7/10` (黄色)
- 临界: `ralph:9/10` (红色)

### 4.4 PRD 故事格式化

```typescript
// prd.ts: formatNextStoryPrompt()
export function formatNextStoryPrompt(story: UserStory): string {
  return `<current-story>

## Current Story: ${story.id} - ${story.title}

${story.description}

**Acceptance Criteria:**
${story.acceptanceCriteria.map((c, i) => `${i + 1}. ${c}`).join('\n')}

**Instructions:**
1. Implement this story completely
2. Verify ALL acceptance criteria are met
3. Run quality checks (tests, typecheck, lint)
4. When complete, mark story as passes: true in prd.json
5. If ALL stories are done, output: <promise>DONE</promise>

</current-story>

---

`;
}
```

---

## 五、完整工作流程

### 5.1 初始化阶段

```
用户触发: ralph build a todo app
        ↓
┌───────────────────────────────────────────┐
│ 1. Hook 检查互斥状态                       │
│    • 检查 UltraQA 是否激活                │
│    • 如果激活 → 拒绝启动                   │
└───────────────────┬───────────────────────┘
                    ↓ 通过
┌───────────────────────────────────────────┐
│ 2. 创建 Ralph 状态                        │
│    • ralph-state.json                      │
│    • iteration=1, max=10                   │
│    • completion_promise="TASK_COMPLETE"    │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 3. 自动激活 Ultrawork                     │
│    • ultrawork-state.json                 │
│    • linked_to_ralph=true                 │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 4. (可选) PRD 模式初始化                   │
│    • 如果 --prd 标志                       │
│    • 创建 prd.json                         │
│    • 创建 progress.txt                     │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 5. 注入 Skill Prompt                       │
│    • 上下文: progress, PRD                 │
│    • 迭代计数: {{ITERATION}}/{{MAX}}       │
│    • Ultrawork 规则                        │
└───────────────────────────────────────────┘
```

### 5.2 执行阶段

```
┌───────────────────────────────────────────┐
│ 迭代 N 开始                                │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 1. 读取上下文                              │
│    • progress.txt (模式、学习)             │
│    • prd.json (当前故事)                   │
│    • ralph-state.json (迭代计数)           │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 2. 执行任务 (Ultrawork 并行模式)           │
│    • 多个代理并行工作                       │
│    • Haiku/Sonnet/Opus 智能路由           │
│    • 后台运行长时间任务                     │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 3. 记录进度                                │
│    • appendProgress()                      │
│    • addPattern()                          │
│    • 更新 prd.json (如适用)                │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 4. 完成检查                                │
│    • detectCompletionPromise()             │
│    • 扫描 transcript.md                    │
└───────────────────┬───────────────────────┘
                    ↓
         ┌──────────┴──────────┐
         ↓                     ↓
    [未检测到]            [检测到完成]
         ↓                     ↓
    iteration += 1        进入验证阶段
    继续迭代 N+1
```

### 5.3 验证阶段

```
┌───────────────────────────────────────────┐
│ 检测到 <promise>TASK_COMPLETE</promise>   │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 1. 启动验证模式                            │
│    • 创建 ralph-verification.json          │
│    • pending=true, attempts=0              │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 2. 调用 Architect Agent                   │
│    Task(subagent_type="architect",        │
│         model="opus",                     │
│         prompt="验证...")                 │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 3. Architect 评估                         │
│    检查:                                   │
│    • 所有需求是否满足？                    │
│    • 实现是否完整？                        │
│    • 有无 bug？                            │
│    • 代码是否编译？                        │
│    • 测试是否通过？                        │
└───────────────────┬───────────────────────┘
                    ↓
         ┌──────────┴──────────┐
         ↓                     ↓
    [批准]                 [拒绝]
         ↓                     ↓
┌─────────────────────┐  ┌─────────────────────┐
│ 清除验证状态         │  │ 记录反馈             │
│ 真正完成             │  │ attempts += 1       │
│ 输出完成消息          │  │ 检查是否超限         │
└─────────────────────┘  └─────────┬───────────┘
                                   ↓
                          ┌────────┴────────┐
                          ↓                ↓
                     attempts < 3      attempts >= 3
                          ↓                ↓
                    继续迭代 N+1        强制接受
```

### 5.4 完成阶段

```
┌───────────────────────────────────────────┐
│ Architect 批准                             │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 1. 清除所有状态                            │
│    • ralph-state.json                     │
│    • ralph-verification.json              │
│    • ultrawork-state.json (如果关联)      │
└───────────────────┬───────────────────────┘
                    ↓
┌───────────────────────────────────────────┐
│ 2. 输出完成消息                            │
│    • 任务真正完成                          │
│    • 所有验收标准通过                      │
│    • 架构师已验证                          │
└───────────────────────────────────────────┘
```

---

## 六、与 Ultrawork 的集成

### 6.1 自动激活机制

Ralph 启动时自动激活 Ultrawork：

```typescript
if (enableUltrawork) {
  const ultraworkState: UltraworkState = {
    active: true,
    reinforcement_count: 0,
    original_prompt: prompt,
    started_at: now,
    last_checked_at: now,
    linked_to_ralph: true  // 关键标志
  };
  writeUltraworkState(ultraworkState, directory);
}
```

### 6.2 Ultrawork 并行执行规则

| 规则 | 说明 |
|------|------|
| **PARALLEL** | 同时发起多个独立 Task 调用 |
| **BACKGROUND FIRST** | 长时间任务使用 `run_in_background: true` |
| **DELEGATE** | 立即委托给专业代理 |
| **SMART ROUTING** | 根据复杂度选择 Haiku/Sonnet/Opus |

### 6.3 智能模型路由

| 任务复杂度 | 模型 | 使用场景 |
|------------|------|----------|
| LOW | Haiku | 简单查找、快速查询 |
| MEDIUM | Sonnet | 标准实现、功能开发 |
| HIGH | Opus | 复杂调试、架构重构 |

### 6.4 可用代理矩阵 (32 个)

| 域 | Low (Haiku) | Medium (Sonnet) | High (Opus) |
|----|-------------|-----------------|-------------|
| **分析** | architect-low | architect-medium | architect |
| **执行** | executor-low | executor | executor-high |
| **搜索** | explore | explore-medium | explore-high |
| **研究** | researcher-low | researcher | - |
| **前端** | designer-low | designer | designer-high |
| **文档** | writer | - | - |
| **视觉** | - | vision | - |
| **规划** | - | - | planner |
| **审查** | - | - | critic |
| **预分析** | - | - | analyst |
| **测试** | - | qa-tester | qa-tester-high |
| **安全** | security-reviewer-low | - | security-reviewer |
| **构建** | build-fixer-low | build-fixer | - |
| **TDD** | tdd-guide-low | tdd-guide | - |
| **代码审查** | code-reviewer-low | - | code-reviewer |
| **数据科学** | scientist-low | scientist | scientist-high |

### 6.5 调用示例

```typescript
// 并行调用多个代理
Task(subagent_type="oh-my-claudecode:architect-low", model="haiku", prompt="快速检查...")
Task(subagent_type="oh-my-claudecode:executor", model="sonnet", prompt="实现功能...")
Task(subagent_type="oh-my-claudecode:designer", model="sonnet", prompt="设计界面...")

// 后台运行长时间任务
Task(subagent_type="oh-my-claudecode:executor", model="sonnet",
     prompt="运行完整测试套件",
     run_in_background=true)

// 复杂任务使用 Opus
Task(subagent_type="oh-my-claudecode:architect", model="opus",
     prompt="深度分析并重构架构...")
```

---

## 七、状态文件结构

### 7.1 目录布局

```
项目根目录/
├── .omc/                              # OMC 状态目录
│   ├── ralph-state.json               # Ralph 循环状态
│   ├── ralph-verification.json        # 架构师验证状态
│   ├── prd.json                       # PRD（产品需求文档）
│   ├── progress.txt                   # 进度日志（迭代记忆）
│   ├── ultrawork-state.json           # Ultrawork 状态（自动激活）
│   ├── ultraqa-state.json             # UltraQA 状态（互斥检查）
│   └── notepads/                      # 计划笔记（可选）
│       └── {plan-name}/
│           ├── learnings.md
│           ├── decisions.md
│           ├── issues.md
│           └── problems.md
└── ...
```

### 7.2 ralph-state.json

```json
{
  "active": true,
  "iteration": 3,
  "max_iterations": 10,
  "completion_promise": "TASK_COMPLETE",
  "started_at": "2025-01-25T10:30:00.000Z",
  "prompt": "build a todo app with React",
  "session_id": "session-abc123",
  "prd_mode": true,
  "current_story_id": "US-002",
  "linked_ultrawork": true
}
```

### 7.3 ralph-verification.json

```json
{
  "pending": true,
  "completion_claim": "TASK_COMPLETE",
  "verification_attempts": 1,
  "max_verification_attempts": 3,
  "architect_feedback": "Missing error handling for API failures",
  "architect_approved": false,
  "requested_at": "2025-01-25T14:30:00.000Z",
  "original_task": "build a todo app with React"
}
```

### 7.4 prd.json

```json
{
  "project": "Todo App",
  "branchName": "ralph/todo-app",
  "description": "Build a todo application with React and TypeScript",
  "userStories": [
    {
      "id": "US-001",
      "title": "创建待办事项列表组件",
      "description": "作为用户，我想要查看待办事项列表",
      "acceptanceCriteria": [
        "列表显示所有待办事项",
        "Typecheck passes"
      ],
      "priority": 1,
      "passes": true,
      "notes": "使用 React.FC 类型"
    },
    {
      "id": "US-002",
      "title": "添加新待办事项",
      "description": "作为用户，我想要添加新的待办事项",
      "acceptanceCriteria": [
        "输入框可用",
        "添加按钮工作",
        "Tests pass"
      ],
      "priority": 2,
      "passes": false
    }
  ]
}
```

### 7.5 progress.txt

```
# Ralph Progress Log
Started: 2025-01-25T10:30:00.000Z

## Codebase Patterns
- 组件使用 React.FC 类型
- 状态管理使用 useState Hook
- 事件处理使用 useCallback 优化

---

## [2025-01-25 14:30] - US-001

**What was implemented:**
- 创建 TodoList 组件
- 实现列表渲染逻辑
- 添加 TypeScript 类型定义

**Files changed:**
- src/components/TodoList.tsx
- src/types/todo.ts

**Learnings for future iterations:**
- React 18 不需要 React.FC，直接函数声明更简洁
- 使用 as const 可以创建更精确的字面量类型

---

## [2025-01-25 16:45] - US-002

**What was implemented:**
- 创建 AddTodoForm 组件
- 实现输入验证
- 连接父组件状态

**Files changed:**
- src/components/AddTodoForm.tsx
- src/App.tsx

**Learnings for future iterations:**
- 受控组件需要同时处理 value 和 onChange
- 表单提交使用 e.preventDefault() 防止刷新

---
```

### 7.6 ultrawork-state.json

```json
{
  "active": true,
  "reinforcement_count": 5,
  "original_prompt": "build a todo app with React",
  "started_at": "2025-01-25T10:30:00.000Z",
  "last_checked_at": "2025-01-25T14:30:00.000Z",
  "linked_to_ralph": true
}
```

---

## 八、文件路径索引

### 8.1 Hook 源文件

| 文件 | 路径 | 说明 |
|------|------|------|
| **index.ts** | `src/hooks/ralph/index.ts` | 统一导出 |
| **loop.ts** | `src/hooks/ralph/loop.ts` | 核心循环逻辑 |
| **prd.ts** | `src/hooks/ralph/prd.ts` | PRD 管理 |
| **progress.ts** | `src/hooks/ralph/progress.ts` | 进度日志 |
| **verifier.ts** | `src/hooks/ralph/verifier.ts` | 架构师验证 |

### 8.2 Skill 定义

| 文件 | 路径 | 说明 |
|------|------|------|
| **SKILL.md** | `skills/ralph/SKILL.md` | Ralph Skill 定义 |

### 8.3 命令文档

| 文件 | 路径 | 说明 |
|------|------|------|
| **ralph.md** | `commands/ralph.md` | Ralph 命令文档 |
| **ralph-init.md** | `commands/ralph-init.md` | PRD 初始化文档 |

### 8.4 HUD 元素

| 文件 | 路径 | 说明 |
|------|------|------|
| **ralph.ts** | `src/hud/elements/ralph.ts` | 状态栏渲染 |

### 8.5 测试文件

| 文件 | 路径 | 说明 |
|------|------|------|
| **prd.test.ts** | `src/__tests__/ralph-prd.test.ts` | PRD 测试 |
| **progress.test.ts** | `src/__tests__/ralph-progress.test.ts` | Progress 测试 |

### 8.6 完整路径 (oh-my-claudecode 插件)

```
~/.claude/plugins/marketplaces/omc/
├── src/
│   ├── hooks/
│   │   └── ralph/
│   │       ├── index.ts
│   │       ├── loop.ts
│   │       ├── prd.ts
│   │       ├── progress.ts
│   │       └── verifier.ts
│   └── hud/
│       └── elements/
│           └── ralph.ts
├── skills/
│   └── ralph/
│       └── SKILL.md
├── commands/
│   ├── ralph.md
│   └── ralph-init.md
└── src/__tests__/
    ├── ralph-prd.test.ts
    └── ralph-progress.test.ts
```

---

## 九、设计哲学

> **"一直工作到任务真正完成"**

### 核心原则

1. **拒绝部分实现** - 必须实现 100% 的需求
2. **拒绝过早停止** - 直到验证通过
3. **拒绝跳过验证** - 架构师必须批准
4. **保持迭代记忆** - 经验和模式跨迭代传递

### 与其他模式的对比

| 特性 | Ralph | Ultrawork | UltraQA | Autopilot |
|------|-------|-----------|---------|-----------|
| 持久化 | ✅ | ✅ | ✅ | ✅ |
| 架构师验证 | ✅ 强制 | ❌ | ❌ | ✅ 强制 |
| PRD 支持 | ✅ | ❌ | ❌ | ✅ |
| 记忆系统 | ✅ | ❌ | ❌ | ✅ |
| 并行执行 | ✅ 自动 | ✅ 核心 | ❌ | ✅ |
| QA 循环 | ❌ | ❌ | ✅ 核心 | ❌ |

---

## 十、使用示例

### 10.1 基本使用

```bash
# 启动 Ralph 模式
ralph build a REST API for user management

# 带迭代限制
ralph implement the feature --max-iterations 15

# 带自定义完成承诺
ralph fix all bugs --promise BUGS_FIXED
```

### 10.2 PRD 模式

```bash
# 使用 PRD 模式
ralph --prd build a todo app with React and TypeScript

# 初始化 PRD（单独）
ralph-init
```

### 10.3 取消模式

```bash
# 取消 Ralph（以及关联的 Ultrawork）
/oh-my-claudecode:cancel
```

---

## 十一、总结

### 技术特点

1. **状态持久化**: JSON 文件存储，跨迭代保持状态
2. **完成检测**: 正则扫描会话记录中的 promise 标签
3. **架构师验证**: 强制验证后再接受完成声明
4. **PRD 模式**: 结构化任务分解，按用户故事推进
5. **记忆系统**: Progress 记录模式和经验，上下文注入
6. **Ultrawork 集成**: 自动激活并行执行模式
7. **HUD 显示**: 实时显示迭代进度 `ralph:3/10`

### 关键文件

| 文件 | 行数 | 职责 |
|------|------|------|
| `loop.ts` | ~450 | 核心循环逻辑 |
| `prd.ts` | ~440 | PRD 管理 |
| `progress.ts` | ~510 | 进度日志 |
| `verifier.ts` | ~270 | 架构师验证 |
| `ralph.ts` (HUD) | ~45 | 状态显示 |

这是一个**自驱动、自验证、持久化**的工作循环系统。

---

*文档生成时间: 2025-01-25*
*基于 oh-my-claudecode v3.5.6*
