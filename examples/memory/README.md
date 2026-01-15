# Memory examples

这份目录用于快速生成一份“真实调用 LLM 的 Memory 例子”，方便你直观看：
- `SessionMemory.messages`（原始对话全量）
- `SessionMemory.initialMessages`（最初 3 条）
- `SessionMemory.recentMessages`（最近窗口：压缩前可到 20，压缩触发后收敛到 10）
- `SessionMemory.middleSummary`（LLM compaction 的产物）
- `EpisodicMemory`（工具/结论/错误等可检索片段）

## 1) 启动服务

确保 `llm.enabled=true` 且 provider 配置完整（baseUrl/model/apiKey）。
推荐把密钥放在本地 `config/application.yml`（已在 `.gitignore` 里忽略）。

启动：
```bash
./mvnw spring-boot:run
```

## 2) 生成一个真实 example（会触发 LLM）

```bash
curl -X POST "http://localhost:8080/api/debug/memory/example?turns=12&topic=%E6%8E%92%E6%9F%A5%E7%94%9F%E4%BA%A7%20API%20p95%20%E5%BB%B6%E8%BF%9F%E5%8D%87%E9%AB%98"
```

返回 JSON 里包含：
- `sessionId` / `workflowId`
- `sessionMemoryFile` / `episodicFile`（落盘路径）
- `middleSummary`（摘要结果）
- `memoryContext`（注入 prompt 的结构）

## 3) 查看落盘的原始数据

示例（以返回的 `sessionId` 为准）：
- `data/memory/sessions/<sessionId>.json`
- `data/memory/episodic/<sessionId>.jsonl`

## 4) 读取某个 session 的 memory/context

```bash
curl "http://localhost:8080/api/debug/memory/session?sessionId=<sessionId>"
curl "http://localhost:8080/api/debug/memory/context?sessionId=<sessionId>&query=HikariCP%20%E6%8C%87%E6%A0%87"
```
