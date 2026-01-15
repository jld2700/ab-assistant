# Architecture（重点：Event Pipeline）

本项目的核心执行链路是 **Plan → Execute → Events → (SSE / Log / Memory)**。

为了避免“谁在发事件、事件去哪了”分散在多个类里，我们把事件流收敛成一个统一入口：
- `ExecutionEventPublisher.emit(event)`：所有事件从这里进入
- `ExecutionEventSink`：事件的“落地/分发”插件点（多个 sink 并行消费同一条事件）

## 1. Event Pipeline 总览

### 1.1 事件对象
`ExecutionEvent` 是统一事件模型（用于实时 UI、持久化回放、Memory 抽取）：
- `workflowId`：一次 /chat run 的唯一标识（Temporal workflowId）
- `timestampMs`
- `type`：`ExecutionEventType`
- `message`：短文本（面向人类）
- `payload`：结构化数据（面向机器/调试）

终止语义：
- `COMPLETED / NEED_USER_INPUT / ERROR` 会被视为 terminal（SSE 端会结束本次 stream）

### 1.2 单入口 + 多 Sink
统一入口：
- `src/main/java/com/abassistant/executor/event/ExecutionEventPublisher.java`

Sink 接口：
- `src/main/java/com/abassistant/executor/event/ExecutionEventSink.java`

> 约束：sink 必须 best-effort（不能因为写日志/写 memory 失败而让 workflow 失败）。

## 2. Sinks 都是干嘛的？

### 2.1 Realtime Sink：`ExecutionEventBusSink`
文件：`src/main/java/com/abassistant/executor/event/sink/ExecutionEventBusSink.java`

职责：
- 把事件写入 `ExecutionEventBus`（内存 fan-out），用于 **实时 SSE**。

特点：
- 不保证持久化；没人订阅时事件会被丢弃（这是预期行为）。
- 一个 `workflowId` 支持多个订阅者（多路 SSE / 多个页面同时看）。

### 2.2 Log Sink：`ExecutionEventLogSink`
文件：`src/main/java/com/abassistant/executor/event/sink/EventLogSink.java`

职责：
- 把事件追加写入日志文件（append-only），用于：
  - 回放/排障
  - sessions 面板展示
  - 未来的数据分析/离线处理

对应落盘实现：
- workflow 视图：`data/executions/{workflowId}.jsonl`（`src/main/java/com/abassistant/executor/storage/FileExecutionEventLog.java`）
- session 视图：`data/sessions/{sessionId}.jsonl`（`src/main/java/com/abassistant/executor/event/sink/SessionExecutionEventLog.java`）

### 2.3 Memory Sink：`MemorySink`
文件：`src/main/java/com/abassistant/executor/event/sink/MemorySink.java`

职责：
- 把事件喂给 `MemoryWriter.onEvent(event)`，由它派生出：
  - `SessionMemory`（对话全文 + middleSummary）
  - `EpisodicMemory`（跨 workflow 可检索片段）

特点：
- Memory 是衍生数据，失败不能影响主执行链路（best-effort）。
- MemoryWriter 内部会做事件过滤（不是所有 event 都会写入 memory）。

## 3. 谁在产生日志/事件？

### 3.1 主生产者：Executor Activities
`ChatExecutionActivitiesImpl` 在关键节点 emit：
- `USER_MESSAGE / PLAN_CREATED / TOOL_CALL / TOOL_RESULT / NEED_USER_INPUT / COMPLETED / ERROR ...`

并且只调用一个入口：
- `ExecutionEventPublisher.emit(event)`

### 3.2 辅助生产者（预留）
目前不单独记录 LLM prompt/response 等“高敏感/高噪声”数据；如需可观测性增强，建议通过新增 sink 或显式事件类型实现，并确保默认关闭与脱敏策略。

## 4. SSE 是怎么工作的？

入口：
- `/chat` 或 `/chat/stream`：`ChatExecutionController.chatStream(...)`

机制：
1) controller 先计算 `workflowId`，并 `eventBus.subscribe(workflowId)` 拿到一个队列
2) Temporal `start`（新 workflow）或 `signal userReply`（同 workflow 继续）
3) controller 发出 `WORKFLOW_ATTACHED`（同样走 publisher），并启动线程不断 poll 队列发 SSE
4) SSE 端会做过滤：只发送少数“用户关心/关键产物”的事件类型（避免过吵）
5) 遇到 terminal event（`COMPLETED/NEED_USER_INPUT/ERROR`）关闭 SSE stream

注意：
- SSE “实时体验”依赖 `ExecutionEventBus`，断线/刷新后历史不会自动补齐；历史回放依赖 log（`data/executions/*.jsonl`）。

## 6. Workflow Control（借鉴 Hooks/Signal 思路）

本项目把“控制面”（暂停/恢复/取消）放在 **Temporal workflow** 内部，而不是用 EventBus：
- Signal：向正在运行的 workflow 发送控制指令（可靠投递、可恢复）
- Checkpoint：workflow 在关键节点检查控制状态（只能在检查点暂停/恢复/取消）

已实现：
- `pause/resume/cancel` signals：`src/main/java/com/abassistant/executor/workflow/ChatWorkflow.java`
- 检查点：`ChatWorkflowImpl.checkpoint(...)`（在 planning 前、每个 step 前执行）
- Debug API：`/api/debug/workflows/pause|resume|cancel`（只发 signal，不启动 workflow）

## 5. 为什么要这么拆？

核心目的：把“事件从哪里来、要去哪里”显式化。

- 统一入口（publisher）让代码阅读变简单：你只需要关心“emit 了什么事件”
- sinks 把用途隔离：
  - Realtime（体验）
  - Log（事实源/回放）
  - Memory（派生上下文）
- 未来扩展简单：加新能力只需要加一个 sink（例如 MetricsSink / TracingSink / RemoteSink），不需要到处改 emit 点
