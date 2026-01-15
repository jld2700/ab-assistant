# Temporal 本地启动（含 Web UI）

本项目 Phase 2 计划使用 Temporal 作为长期基础设施（Executor 状态机）。这里提供本地一键启动 Temporal Server + Web UI 的方式。

## 1. 启动

在项目根目录执行：
```bash
docker compose -f docker-compose.temporal.yml up -d
```

## 2. 访问 Web UI

- Temporal Web UI：`http://localhost:8233`
- Temporal gRPC：`localhost:7233`

说明：本地 compose 默认不暴露 Postgres 到宿主机端口（只在容器网络内使用），避免和你本机的 `5432` 冲突。

## 3. 常用命令（可选）

进入 admin-tools 容器：
```bash
docker compose -f docker-compose.temporal.yml exec temporal-admin-tools bash
```

说明：容器里同时有 `tctl`（已标记弃用）和新的 `temporal` CLI；这里为了简单仍用 `tctl` 示例。

列出 namespace：
```bash
tctl namespace list
```

创建 namespace（如需）：
```bash
tctl namespace register --namespace abassistant --description "AB Assistant"
```

## 4. 停止与清理

停止：
```bash
docker compose -f docker-compose.temporal.yml down
```

删除数据卷（会清空 Temporal/Postgres 数据）：
```bash
docker compose -f docker-compose.temporal.yml down -v
```
