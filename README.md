# AB Assistant（AB 智能助手）
面向业务/运维场景的智能助手：以「智能客服问答」与「智能问题诊断」为核心，用 RAG + Agent（Planning）能力把知识检索、工具调用与对话编排串起来，并通过统一的 `/chat`（SSE）接口对外提供服务。

## 目录
- [功能清单](#功能清单)
- [技术栈](#技术栈)
- [架构概览](#架构概览)
- [快速开始（本地开发）](#快速开始本地开发)
- [API（约定）](#api约定)
- [Roadmap](#roadmap)
- [贡献](#贡献)
- [License](#license)

## 功能清单
- 已规划
  - 智能客服问答：基于知识库/FAQ/文档的检索增强问答（RAG）。
  - 智能问题诊断：结合业务指标/日志/告警知识进行多轮诊断与建议输出。
- 第一阶段（MVP）
  - 提供一个可用的 `Planning Agent`。
  - 对外提供 `POST /chat`（SSE）接口，支持基础多轮对话与（可选）检索增强。

## 技术栈
- Java：JDK 8+（建议 17）
- 构建：Maven
- 框架：Spring Boot
- ORM：MyBatis-Plus
- 存储：MySQL（业务数据）
- 缓存：Redis
- 向量库：Qdrant
- 大模型：DeepSeek / 硅基流动（SiliconFlow）等（通过可插拔 Provider 接入）

## 架构概览
核心链路（建议实现目标）：
1. API 层接收对话请求（用户输入 + 会话上下文）。
2. Planning Agent 生成计划：是否需要检索、是否需要调用工具、如何组织回答。
3. （可选）RAG：查询改写 → 向量检索（Qdrant）→ 片段重排/过滤 → 组装上下文。
4. LLM 生成：结合系统提示词 + 工具结果 + 检索上下文输出最终回答。
5. 记忆与审计：将会话、工具调用、检索命中写入 MySQL/Redis（按需要）。

## 快速开始（本地开发）
> 下面是推荐的本地启动约定；具体以项目代码与 `application.yml` 为准。

### 依赖
- JDK 8+（建议 17）
- Maven 3.9+
- MySQL 8+
- Redis 6+
- Qdrant 1.x

### 配置
建议将敏感配置放到环境变量或私有配置文件中，示例（命名可自行调整）：
- `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD`
- `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD`
- `QDRANT_URL` / `QDRANT_API_KEY`（如启用鉴权）
- `LLM_PROVIDER`（例如 `deepseek` / `siliconflow`）
- `LLM_API_BASE` / `LLM_API_KEY` / `LLM_MODEL`

### 启动
```bash
./mvnw -q -DskipTests package
java -jar target/ab-assistant-0.0.1-SNAPSHOT.jar
```

也可以直接运行（开发态更方便）：
```bash
./mvnw spring-boot:run
```

验证服务已启动：
```bash
curl 'http://localhost:8080/hello'
```

## API（约定）
### `POST /chat`
用于对话/问答的统一入口（SSE 事件流）。最终答案在 `COMPLETED` 事件的 `payload.answer`。

请求示例：
```bash
curl -N -X POST 'http://localhost:8080/chat' \
  -H 'Content-Type: application/json' \
  -d '{
    "sessionId": "demo",
    "message": "如何排查接口延迟升高？",
    "context": {},
    "metadata": {
      "userId": "u_123"
    }
  }'
```

SSE 事件结构（示例）：
- `WORKFLOW_ATTACHED`：开始/续跑
- `PLAN_CREATED`：产出 plan（payload.plan）
- `TOOL_RESULT`：工具结果（payload.result）
- `NEED_USER_INPUT`：需要用户补充（payload.question）
- `COMPLETED`：最终答案（payload.answer）

### `POST /planner/plan`
仅生成 Plan（用于调试/可视化规划），返回 JSON：
```bash
curl -X POST 'http://localhost:8080/planner/plan' \
  -H 'Content-Type: application/json' \
  -d '{"sessionId":"demo","message":"如何排查接口延迟升高？","context":{},"metadata":{}}'
```

## Roadmap
- [ ] 会话管理与记忆（短期 Redis / 长期 MySQL）
- [ ] RAG：数据入库、embedding、chunking、检索/重排、引用返回（citations）
- [ ] 工具调用：诊断工具（日志/指标/告警查询）与权限隔离
- [ ] 可观测性：结构化日志、traceId 贯穿、关键链路耗时指标
- [ ] 安全：提示词注入防护、敏感信息脱敏、审计与限流

## 贡献
欢迎提 Issue / PR：
- 建议在 PR 中说明「问题背景、方案、影响范围、验证方式」
- 变更涉及接口/配置时同步更新本 README

## License
待补充（TBD）。
