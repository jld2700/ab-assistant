# AB Assistant UI (Frontend)

这是一个独立的前端开发服务（Vite + React），用于更直观地观察：
- session 列表
- session 下的 workflow 列表
- workflow event timeline（一次 `/chat` 的所有事件）
- SessionMemory / EpisodicMemory / MemoryContext

## 运行

1) 启动后端（Spring Boot）在 `http://localhost:8080`

2) 启动前端：
```bash
cd frontend
npm install
npm run dev
```

打开 `http://localhost:5173/sessions`

## Chat（SSE）

聊天页：`http://localhost:5173/chat`

说明：
- 后端 SSE 是 **POST** `/chat/stream`（不是 EventSource 的 GET），前端用 `fetch + ReadableStream` 手动解析 SSE。
- 当 workflow 发出 `NEED_USER_INPUT` 后，你仍然用同一个页面继续发消息（同一个 `sessionId`），后端会把这次请求当成 signal（继续同一个 workflow）。

## 看不到数据时

- 先确认后端能访问：`http://localhost:8080/api/debug/sessions`
- 如果后端不在 8080，启动前端时指定：
  - `VITE_BACKEND_URL=http://localhost:8081 npm run dev`
- 页面左侧如果显示 `No sessions found`，可以点 `generate demo session` 自动写入一份示例数据（不依赖 Temporal）。

## 说明

- 前端通过 Vite proxy 访问后端（见 `frontend/vite.config.ts`），默认代理：
  - `/api/*` → `http://localhost:8080`
  - `/debug/*` → `http://localhost:8080`
- 相关后端接口：
  - `/api/debug/sessions`
  - `/api/debug/sessions/workflows`
  - `/api/debug/event-logs/read`
  - `/api/debug/memory/session`
  - `/api/debug/memory/episodic`
  - `/api/debug/memory/context`
