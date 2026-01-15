# Tooling（工具模块）

目标：把 Tool 的定义/配置/展示与 Planner（Plan 数据结构）拆开，Planner 只“引用可用工具清单”，不负责工具的注册与管理。

## 1. 核心概念

- `ToolSpec`：工具元信息（name/description/schemaJson）
- `ToolRegistry`：读取配置并输出 `AVAILABLE_TOOLS` 与 `TOOL_SCHEMAS_JSON`（给 Planner prompt 注入）
- 工具执行（Executor）：在 Temporal Activities 里按 `toolName` 分发执行（目前实现了 `web_search`）

代码位置：
- `src/main/java/com/abassistant/tool/ToolSpec.java`
- `src/main/java/com/abassistant/config/ToolProperties.java`
- `src/main/java/com/abassistant/tool/ToolRegistry.java`

## 2. 配置（application.yml）

默认会内置两个工具：`kb_search`、`web_search`。

`web_search`（Tavily）执行配置：
```yaml
web-search:
  tavily:
    enabled: true
    apiKey: "YOUR_TAVILY_API_KEY"
    baseUrl: "https://api.tavily.com"
    searchDepth: "basic" # basic | advanced
```

自定义工具列表：
```yaml
tools:
  tools:
    - name: kb_search
      description: Search in knowledge base
      schemaJson: |
        {"type":"object","properties":{"query":{"type":"string"},"topK":{"type":"integer"}},"required":["query"]}
    - name: metrics_query
      description: Query metrics
      schemaJson: |
        {"type":"object","properties":{"metric":{"type":"string"},"from":{"type":"string"},"to":{"type":"string"}},"required":["metric","from","to"]}
```

## 3. Planner 如何使用

- Planner 在构造 prompt 时调用：
  - `ToolRegistry.formatAvailableTools()`
  - `ToolRegistry.formatToolSchemasJson()`
- Planner 的 `PlanStep` 里，工具调用统一用：
  - `type = TOOL`
  - `toolName/toolArgs` 指向具体工具及参数

## 4. Executor 如何执行（Phase 2）

- 入口：`POST /chat`（或 `/chat/stream`，SSE 事件流）
- 执行：`ChatExecutionActivitiesImpl.executeTool(...)` 根据 `toolName` 调用具体实现
- `web_search`：调用 Tavily Search API（启用 `include_raw_content`），将 raw 结果落盘到 `data/tool-raw/{workflowId}/{stepId}.json`
- 后续 `GENERATE`：不会依赖前端传回 tool 输出，而是会从 `rawRef` 读取并抽取 `documents[]`（title/url/content）拼进 prompt

多轮（ASK_USER）说明：
- 多轮仍走 `/chat`（或 `/chat/stream`），同一个 `sessionId` 会 attach 到同一个 Temporal workflow（通过 signal 续跑）
