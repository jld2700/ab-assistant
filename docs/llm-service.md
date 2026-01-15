# LLM Service（Provider 方案）

目标：通过 `provider` 方式接入多个 LLM 服务（例如 DeepSeek、硅基流动/SiliconFlow），对上层（Planner/Executor/ChatService）提供统一的 `LlmService` 调用入口。

## 1. 设计原则

- 上层只依赖 `LlmService`，不关心具体厂商差异
- 通过 `llm.provider` 选择默认 Provider（也可未来扩展为按租户/请求选择）
- Provider 只负责“默认参数/鉴权/URL 规则”等差异；HTTP 调用保持 OpenAI-compatible（`/v1/chat/completions`）
- 未配置或配置不完整时，`LlmService.isEnabled()` 为 false，上层应降级（例如使用 RuleBasedPlanner）

## 2. Provider 列表

- `openai`：OpenAI-compatible 默认 Provider
- `deepseek`：DeepSeek（OpenAI-compatible）
- `siliconflow`：硅基流动/SiliconFlow（OpenAI-compatible）

## 3. 配置（application.yml）

最小示例（仅启用一个 Provider）：
```yaml
llm:
  enabled: true
  provider: deepseek  # openai | deepseek | siliconflow
  deepseek:
    apiKey: <YOUR_API_KEY>
    baseUrl: https://api.deepseek.com
    model: deepseek-chat
```

同时配置多个 Provider（通过 `llm.provider` 切换默认）：
```yaml
llm:
  enabled: true
  provider: siliconflow

  openai:
    apiKey: ${OPENAI_API_KEY}
    baseUrl: https://api.openai.com
    model: gpt-4o-mini

  deepseek:
    apiKey: ${DEEPSEEK_API_KEY}
    baseUrl: https://api.deepseek.com
    model: deepseek-chat

  siliconflow:
    apiKey: ${SILICONFLOW_API_KEY}
    baseUrl: https://api.siliconflow.cn
    model: <your-model>
```

说明：
- `baseUrl` 支持传入带或不带 `/v1`，客户端会自动拼接到 `.../v1/chat/completions`（并避免重复）。
- 具体 `model` 名称以对应 Provider 文档/控制台为准。

## 4. 代码位置

- 统一调用入口（一个实现类覆盖所有 Provider）：`src/main/java/com/abassistant/llm/LlmService.java`
- Provider 选择逻辑：`src/main/java/com/abassistant/llm/provider/ProviderSelector.java`
- Provider 实现：`src/main/java/com/abassistant/llm/provider/*Provider.java`
- Provider 配置载体：`src/main/java/com/abassistant/config/LlmProperties.java`
- Provider 解析结果：`src/main/java/com/abassistant/llm/LlmProviderConfig.java`

## 5. 执行事件日志（EventLog）

为避免在代码里到处加“打印/落盘”，本项目把执行过程统一写入 EventLog（JSONL）。

查看：
- UI：`GET /debug/event-logs`
- API：`GET /api/debug/event-logs/read?workflowId=...&limit=200`
