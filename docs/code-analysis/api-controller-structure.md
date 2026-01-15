# AB Assistant Code Analysis

## Scope & Context

Scope (per your question about controller/package/API “混乱”):
- `src/main/java/com/abassistant/controller/PlannerController.java:1`
- `src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:1`
- `src/main/java/com/abassistant/config/SseExecutorConfig.java:1`
- `src/main/java/com/abassistant/controller/debug/ExecutionLogController.java:1`
- Related execution chain: `src/main/java/com/abassistant/executor/workflow/ChatWorkflowImpl.java:1`, `src/main/java/com/abassistant/executor/workflow/ChatExecutionActivitiesImpl.java:1`
- Event logs storage/reader: `src/main/java/com/abassistant/executor/storage/FileExecutionEventLog.java:1`, `src/main/java/com/abassistant/executor/storage/ExecutionEventLogReader.java:1`

Goal:
- Clarify `/chat` vs `/chat/stream` vs plan-only API responsibilities.
- Normalize package placement so Web Controllers live under `com.abassistant.controller.*`.
- Reduce endpoint naming ambiguity (“/chat 但只返回 plan”).

Runtime assumptions (observed from code/docs):
- Spring Boot 2.7.x app root package is `com.abassistant` (`src/main/java/com/abassistant/ABAssistantApplication.java:1`), so subpackages are auto-scanned.
- Temporal is used for the executor workflow when enabled.

## High-Level Architecture Map

Text map (→ is “calls/depends on”):

```
HTTP
  ├─ POST /planner/plan (JSON)
  │    PlannerController → PlannerService → LlmPlanner → LlmService → Provider HTTP
  │
  ├─ POST /chat (SSE) [alias: /chat/stream]
  │    ChatExecutionController → Temporal(ChatWorkflowImpl)
  │      → ChatExecutionActivitiesImpl
  │        → PlannerService (PLAN)
  │        → TavilyWebSearchClient (TOOL: web_search)
  │        → LlmService (ASK_USER / GENERATE)
  │        → ExecutionEventBus (for SSE)
  │        → ExecutionEventLog (for behavior/event logs)
  │
  └─ GET /debug/event-logs (+ /api/debug/event-logs*)
       ExecutionLogController → ExecutionEventLogReader → JSONL files
```

Key separation:
- Planner (“只产出 Plan”) is synchronous JSON.
- Executor (“跑 plan + tool + generate + ASK_USER”) is Temporal-backed and emits an SSE event stream.
- Event logs are written to an append-only JSONL store for later inspection.

## Domain Flow Analysis: Chat API

### Flow A: Plan-only (debug/visualization)

Endpoint:
- `POST /planner/plan` in `PlannerController` (`src/main/java/com/abassistant/controller/PlannerController.java:20`)

Call chain:
1. Controller reads `ChatRequest` and calls `PlannerService.plan(message, context)` (`src/main/java/com/abassistant/controller/PlannerController.java:21`).
2. `PlannerService` uses `LlmPlanner` to build a strong-JSON prompt and calls `LlmService.chatCompletions(...)` (`src/main/java/com/abassistant/planner/PlannerService.java:22`, `src/main/java/com/abassistant/planner/impl/LlmPlanner.java:18`).
3. Response is parsed into `Plan` and returned as JSON response payload (`ChatResponse.plan`).

Notes:
- This endpoint is intentionally “planner-only”; it does not execute tools or generate a final answer.

### Flow B: Execute (SSE) with multi-turn

Endpoint:
- `POST /chat` (alias `/chat/stream`) in `ChatExecutionController` (`src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:46`)

Start/attach + SSE wiring:
1. Controller builds a stable `workflowId` from `sessionId` as `chat-{sessionId}` (`src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:126`).
2. It subscribes to `ExecutionEventBus` for that workflowId and starts (or signals) the Temporal workflow:
   - Start: `WorkflowClient.start(stub::run, request)` (`src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:71`)
   - If already started: `stub.userReply(...)` (`src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:76`)
3. It streams events until a terminal event (`COMPLETED/NEED_USER_INPUT/ERROR`) (`src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:98` and `src/main/java/com/abassistant/executor/event/ExecutionEvent.java:40`).

Workflow execution:
1. `ChatWorkflowImpl.run(...)` emits a start event, generates a `Plan`, then iterates executing steps (`src/main/java/com/abassistant/executor/workflow/ChatWorkflowImpl.java:28`).
2. If a step needs user input:
   - Activities emit `NEED_USER_INPUT` with `payload.question` (`src/main/java/com/abassistant/executor/workflow/ChatExecutionActivitiesImpl.java:116`).
   - Workflow awaits signal `userReply(...)` (`src/main/java/com/abassistant/executor/workflow/ChatWorkflowImpl.java:55`).
   - Next `/chat` request with the same `sessionId` attaches to the same workflow and signals `userReply` (controller catch `WorkflowExecutionAlreadyStarted`).
3. Final answer:
   - Activities emit `COMPLETED` with `payload.answer` (`src/main/java/com/abassistant/executor/workflow/ChatExecutionActivitiesImpl.java:136`).

## Module Briefings

### Web Controllers (统一放到 `com.abassistant.controller.*`)

- `PlannerController` (plan-only JSON): `src/main/java/com/abassistant/controller/PlannerController.java:12`
- `ChatExecutionController` (executor SSE): `src/main/java/com/abassistant/controller/executor/ChatExecutionController.java:28`
- `ExecutionLogController` (debug UI + APIs): `src/main/java/com/abassistant/controller/debug/ExecutionLogController.java:14`
- `SseExecutorConfig` (SSE thread pool bean): `src/main/java/com/abassistant/config/SseExecutorConfig.java:9`

Rationale:
- “Web boundary” classes live under one top-level `controller` package; executor/planner internals remain under `executor/*` and `planner/*`.

### Executor internals (Temporal)

- `ChatWorkflowImpl` holds the long-lived state machine and waits for user input via signal (`src/main/java/com/abassistant/executor/workflow/ChatWorkflowImpl.java:55`).
- `ChatExecutionActivitiesImpl` performs side effects:
  - planning (`PlannerService`)
  - tool execution (`TavilyWebSearchClient`)
  - LLM calls for `ASK_USER`/`GENERATE` (`LlmService`)
  - emits events and appends JSONL logs (`src/main/java/com/abassistant/executor/workflow/ChatExecutionActivitiesImpl.java:179`).

### Event logs

- Append-only store: `FileExecutionEventLog` writes `data/executions/{workflowId}.jsonl` with workflowId sanitization (`src/main/java/com/abassistant/executor/storage/FileExecutionEventLog.java:22`).
- Reader API: `ExecutionEventLogReader` lists and reads logs, also sanitizes file name (`src/main/java/com/abassistant/executor/storage/ExecutionEventLogReader.java:45`).

## Improvement & Testing Suggestions

Low-intrusion improvements:
- Add a config gate for debug endpoints (`/debug/*`, `/api/debug/*`) if you plan to deploy beyond local environments.
- Consider moving `SseExecutorConfiguration` to a dedicated config package later (e.g. `com.abassistant.config`) if you want controller packages to stay “pure web handlers”.

Logging risks:
- Do not persist sensitive prompts/responses by default; if you add such events later, keep them gated and redacted.

Testing:
- Keep the existing MVC tests for `/planner/plan` as “planner contract”.
- If needed later: add an integration test that hits `/chat` and asserts the first SSE event is `WORKFLOW_ATTACHED` when Temporal is enabled.

## Next Steps

- Decide whether `/chat/stream` should remain as a stable alias (recommended for backwards compatibility).
- If you want “one endpoint only” externally, standardize clients on `POST /chat` (SSE) and treat `/planner/plan` as internal tooling/debug.

## Open Questions

- `/debug/event-logs` 是否只在 `dev` profile 开启？还是长期保留但加鉴权？
- `/planner/plan` 是否需要版本化（例如 `/api/v1/planner/plan`）以便后续迭代不破坏前端/调用方？
