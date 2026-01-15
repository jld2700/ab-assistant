# Phase 3：Memory（分层检索方案）

目标：在不侵入执行主流程的前提下，引入可迭代的记忆系统。记忆的“事实来源”统一来自 `ExecutionEventLog`（事件源），记忆层只做抽取、压缩、索引与检索注入。

## 1. 范围（你已确认）

我们只做三类记忆 + 一套分层检索策略：
- **Session Memory**：会话记忆（L0 recent window + L1 middle summary）
- **Episodic Memory**：语义可检索的经历索引（semantic）
- **Fact Memory**：稳定事实/偏好/约束（structured facts）

分层检索采用：
- **Recent（L0）**：最近消息/最近事件（无需检索）
- **Middle Summary（L1）**：会话摘要快照（无需检索）
- **Semantic（L2）**：语义检索召回（向量/关键词 + 重排 + 压缩）

> 说明：Fact Memory 不单独作为 “Lx”，而是作为 **强约束上下文**（通常放在 prompt 前部），可视为“常驻层”。

## 2. 概念定义

### 2.1 Recent（L0）
目的：保证当前对话连续性，低成本、强相关。

来源（建议）：
- 最近 N 条用户输入（message）
- 最近 N 条关键事件（`PLAN_CREATED`、`TOOL_RESULT`、`NEED_USER_INPUT`、`COMPLETED` 的摘要）

注入形态：
- 简短 bullets 或结构化片段（避免大段原文）

### 2.2 Session Memory（L1 / Middle Summary）
目的：把本 session 的“长历史”压缩成一个可更新的“会话状态快照”。

> 解释：这里的 **Middle Summary** 就是“会话中间层的重点摘要”。它不是“最近几句原文”（那是 L0 Recent），而是一份随会话滚动更新的 **snapshot**：让系统在不携带完整聊天记录的情况下，仍然知道“我们聊到哪了、已经确认了什么、还缺什么”。

补充：在存储层，我们把 L0 对话原料也放进 `SessionMemory`，但 **不是全量保存**，而是做“窗口化”：
- `initialMessages`：保留最初 N 条（例如 3 条，永不丢）
- `recentMessages`：保留最近窗口（稳定期 10 条；在 LLM 压缩未触发前可临时放宽到 20 条）
- 中间被挤出的历史不会丢失语义：它们会被压缩进 `middleSummary`（见下方 compaction 策略）

Middle Summary 的处理策略（推荐默认，避免频繁调用 LLM）：
- **消息原料**：每次 event 到来，先把对话消息写入：
  - `SessionMemory.messages[]`（全量原始对话，便于回放/调试；不带 `evidenceRef/ref`）
  - `SessionMemory.initialMessages[] / recentMessages[]`（窗口化视图，用于 prompt 注入）
- **压缩触发（LLM compaction）**：不是“来一条就总结一次”，而是满足任一条件才触发一次 LLM 更新：
  - `COMPLETED` 时强制压缩一次（落一个更稳定的会话摘要）
  - 或者新增消息数达到阈值（例如 6 条）且距离上次压缩超过最小间隔（例如 60s）
- **输入**：`existingMiddleSummary + messagesToCompress`（通常是 recentMessages 里“即将被挤出窗口”的那一段；避免把大量原文塞给 LLM）
- **输出**：严格 JSON（`bullets/pendingClarifications/constraints`），覆盖写回 `SessionMemory.middleSummary`

一个直观例子：
- L0 Recent：最近 6~12 条“原始对话片段/关键事件片段”（例如用户刚补充了“最近发布了”）。
- L1 Middle Summary：会话快照（例如：`目标=排查 p95 变慢`，`已确认=生产环境+MySQL+HikariCP+最近发布`，`待确认=慢查询/连接池指标`）。

内容建议（MVP）：
- `bullets`：滚动摘要（建议 6~10 条 bullets，必要时可退化为 1~2 段短文）
- `pendingClarifications`：待澄清的信息缺口（用于 ASK_USER / 触发澄清）
- `constraints`：本 session 的执行约束（用自然语言短句表达，包含“硬约束 + 本次会话已确认的范围/决定”）

说明：我们不再额外引入“置顶项/锚点”这类独立字段，避免和事实记忆混淆；本次会话“必须一直成立的前提/范围/决定”统一作为 `constraints[]` 的一部分，用自然语言表达即可（更利于模型理解）。

特点：
- **upsert**（每次更新覆盖/合并），而非 append-only。

### 2.3 Episodic Memory（L2 / Semantic）
目的：在“需要历史证据/类似案例/远处信息”时，按语义召回相关片段。

数据形态：
- 原始来源：`ExecutionEventLog`（JSONL）
- 检索索引：从事件中抽取可检索片段（embedding + metadata）

典型索引事件：
- `TOOL_RESULT`：工具结果摘要（包含 `toolName/stepId/rawRef` 引用）
- `COMPLETED`：最终结论摘要
- `ERROR`：错误与修复建议（如果有）

注入形态：
- 召回 topK（例如 10~30）→ 重排 → 压缩成 3~8 条 bullets + 引用（rawRef/url）

### 2.4 Fact Memory（structured facts）
目的：跨多轮/跨 workflow 复用的稳定信息（偏好/约束/环境事实）。

MVP 写入策略（安全优先）：
- 只写 **用户显式表达** 的事实/偏好（如 “记住：以后用中文回答”“我们用 MySQL”）
- 其他来自工具/推断的事实先作为 `candidate`（后续可增加确认流程）

读取策略：
- 优先级高、内容短（1~10 条），常驻注入在 prompt 前部。

## 3. Memory 数据结构（建议）

本节是为了把“分层检索”落到可实现的数据模型：哪些对象要存、字段大概长什么样、如何和 `ExecutionEventLog` 关联。下面的结构偏通用（不绑定具体存储实现），后续可映射到文件/内存/MySQL/Qdrant。

### 3.1 MemoryContext（一次请求最终注入 prompt 的结构）
`MemoryContext` 是“分层检索”的最终产物：它只包含 **已准备好注入 prompt** 的内容（短、可控、带预算、可溯源），不直接暴露存储层对象（SessionMemory/EpisodicMemoryEntry/FactItem）。

设计原则（MVP）：
- **可注入**：字段内容应当是短文本/bullets，避免把 raw 塞进 prompt
- **可控**：每一层都有预算（条数/字符），超限就压缩/截断
- **可解释**：可选携带 `evidenceRef`，让关键结论/事实能回指来源（EventLog/rawRef/URL）
- **去耦**：EventLog 是原始日志；MemoryContext 只读 Memory Stores（必要时通过 evidenceRef 回溯）

建议结构（JSON schema 形态）：
- `constraints[]`：会话/用户级硬约束（优先级最高）
- `profileFacts[]`：稳定事实/偏好（仅 `key/value`，key 建议用自然语言短标签，便于模型理解）
- `middleSummary`：Middle Summary（中间层摘要快照）
- `recent[]`：最近窗口（L0）
- `semantic[]`：语义召回压缩包（L2）
- `budget`（可选）：本次各层预算消耗（便于调试）

建议结构（JSON 形态示例）：
```json
{
  "constraints": [
    "工具不允许副作用",
    "回答要给可执行步骤/命令",
    "本次只排查 DB 侧，缓存先不看"
  ],
  "profileFacts": [
    {"key": "语言", "value": "中文"},
    {"key": "环境", "value": "Spring Boot + MySQL + HikariCP"}
  ],
  "middleSummary": {
    "bullets": [
      "目标：排查生产环境 API p95 变慢",
      "已确认：Spring Boot + MySQL + HikariCP；最近发布后开始变慢",
      "当前进度：已完成 web_search；下一步需要指标/慢查询证据"
    ],
    "pendingClarifications": [
      "是否存在慢查询？",
      "HikariCP active/idle/等待队列指标是多少？"
    ]
  },
  "recent": [
    {"role":"user","text":"最近发布后变慢了","ts":1768300100000},
    {"role":"assistant","text":"我需要你补充：是否有慢查询/连接池指标？","ts":1768300120000}
  ],
  "semantic": [
    {
      "text": "HikariCP 连接池耗尽常导致 p95 上升；建议检查 active/idle/等待队列，并结合慢查询验证",
      "score": 0.72,
      "evidenceRef": {
        "sourceType": "TOOL",
        "eventType": "TOOL_RESULT",
        "ref": {
          "toolName": "web_search",
          "digestBullets": ["可能原因：连接池耗尽、慢查询、外部依赖抖动...."]
        }
      }
    }
  ],
  "budget": {
    "constraintsMax": 10,
    "profileFactsMax": 10,
    "sessionBulletsMax": 10,
    "recentMax": 12,
    "semanticBulletsMax": 8
  }
}
```

### 3.2 SessionMemory（会话记忆，L0+L1）
你希望的 SessionMemory 是“一个对象里同时包含：
- **对话原料（L0 原料）**：
  - `messages`：原始对话全量（不带 evidenceRef/ref）
  - `initialMessages + recentMessages`：用于注入的窗口视图（初始 3 条 + recent 10 条，压缩未触发时可放宽到 20 条）
- **Middle Summary（L1）**：对会话长历史的压缩摘要（派生）

它属于 **独立派生数据（应用数据）**：不和 EventLog 混在一起；EventLog 仍然只是原始日志来源。

特点：
- **upsert**（每次更新覆盖/合并），而非 append-only。
- SessionMemory **只存对话**（用户/助手/系统的消息文本），不存工具调用结果；工具结果仍然以 EventLog 为准，并在 Episodic/Recent 阶段按需抽取与压缩。

建议数据结构（JSON 形态示意）：
```json
{
  "ownerId": "u_123",
  "sessionId": "s_abc",
  "version": 7,
  "updatedAt": 1768305686617,

  "messages": [
    {"role": "user", "text": "我们生产接口 p95 变慢了，最近发布后开始变慢", "ts": 1768300100000},
    {"role": "assistant", "text": "我需要你补充：是否有慢查询/连接池指标？", "ts": 1768300120000}
  ],
  "initialMessages": [
    {
      "role": "user",
      "text": "我们生产接口 p95 变慢了，最近发布后开始变慢",
      "ts": 1768300100000
    },
    {
      "role": "assistant",
      "text": "我需要你补充：是否有慢查询/连接池指标？",
      "ts": 1768300120000
    }
  ],
  "recentMessages": [
    {
      "role": "user",
      "text": "我看了下，HikariCP active 49/50，等待队列很高",
      "ts": 1768300200000
    }
  ],

  "middleSummary": {
    "bullets": [
      "目标：排查生产环境 API p95 变慢",
      "已确认：最近发布后开始变慢",
      "当前进度：已完成 web_search；下一步需要指标/慢查询证据"
    ],
    "pendingClarifications": [
      "是否存在慢查询？",
      "HikariCP active/idle/等待队列指标是多少？"
    ],
    "constraints": [
      "工具不允许副作用",
      "输出需要可执行步骤和命令",
      "本次只排查 DB 侧，缓存先不看"
    ]
  },
  "lastEventCursor": {
    "workflowId": "chat-s_abc",
    "timestampMs": 1768305686617
  }
}
```

建议字段：
- `ownerId`：建议是 `userId`（若暂时没有就先用 `sessionId`）
- `sessionId`
- `messages[]`：原始对话全量（不带 `evidenceRef/ref`，不包含工具结果）
- `initialMessages[]`：最初 N 条消息（例如 3 条，永不丢；不需要 `evidenceRef/ref`）
- `recentMessages[]`：最近窗口消息（稳定期 10 条；压缩未触发前可临时放宽到 20 条；不需要 `evidenceRef/ref`）
- `middleSummary`：L1 Middle Summary（派生）
  - `bullets[]`
  - `pendingClarifications[]`
  - `constraints[]`（自然语言短句，包含“硬约束 + 会话范围/决定”）
- `updatedAt`
- `version`：用于防止并发覆盖（乐观锁）
- `lastEventCursor`：增量消费 eventlog 的游标（例如 `workflowId + timestampMs` 或 “最后一次处理到的事件位置”）

### 3.3 RecentItem（L0 Recent 的构建素材）
Recent 的来源可以是“最近对话”+“最近关键事件摘要”。关键点是：**它不一定要持久化成一个新表**，可以直接从 EventLog 按窗口抽取；如果你选择把对话窗口落在 `SessionMemory.initialMessages/recentMessages`，那 Recent 也可以直接从这里按预算构造出来。

建议字段（可临时对象）：
- `role`：`user|assistant|tool|system`
- `text`：短文本（必要时截断）
- `ts`

### 3.4 EpisodicMemory（L2 Semantic 存储）
定位：EpisodicMemory 是一份 **“可检索的高价值片段库”**，用于 L2 Semantic 召回。它不是全量日志的副本，也不是全量聊天记录（对话原料在 `SessionMemory.initialMessages/recentMessages`）。

它解决的问题是：当用户问到“更早的细节/历史结论/工具结果/曾经出现过的错误”，我们能用语义相似（或关键词）从历史里捞出相关片段，再压缩后注入 prompt。

最小结构（概念表达；落地一般是表/集合，而不是一个大 JSON 对象）：
- 一组 **append-only** 的 `EpisodicMemoryEntry`（见下节）
- 检索能力：
  - MVP：关键词/倒排（先跑通）
  - 推荐：向量检索（embedding）+ 过滤（ownerId/sessionId）+ 重排 + 压缩

写入来源（建议默认只选高价值事件）：
- ✅ `TOOL_RESULT`（工具结果摘要）
- ✅ `COMPLETED`（最终结论摘要）
- ✅ `ERROR`（错误原因 + 修复结论摘要）
- ⛔ `PLAN_CREATED`（默认不写；除非你明确希望“上次计划/步骤”可检索）

读取范围（先定一个默认，后续可配置）：
- 默认：只在 `ownerId` 范围内召回
- 是否跨 session：由 `sessionId` 过滤策略决定（MVP 可以先允许跨 session，但优先加权同 session）

#### 3.4.1 EpisodicMemoryEntry（索引单元）
特点：**追加为主（append-only）**、可检索（embedding）。

定位：
- EpisodicMemoryEntry 不是“全量事件复制”，而是从 EventLog 中挑选/压缩出来的 **高价值可检索片段**（用于 L2 Semantic 召回）。
- 典型来源：`TOOL_RESULT` / `COMPLETED` / `ERROR`（`PLAN_CREATED` 一般不必进 Episodic，除非你希望“上次的计划/步骤”可检索）。

建议字段：
- `id`
- `ownerId`、`sessionId`（是否跨 session 召回由策略决定）
- `workflowId`、`stepId`（如果有）
- `eventType`：`TOOL_RESULT|COMPLETED|ERROR|...`
- `text`：用于检索的“去敏+截断”的短摘要（不是 raw）
- `importance`：0~1（MVP 可默认 0.5）
- `createdAt`
- `evidenceRef`：引用原始数据（见下节）
- `vectorId`：向量库 id（若启用 embedding）

示例（来自工具结果的一条 EpisodicMemoryEntry）：
```json
{
  "id": "epi_001",
  "ownerId": "u_123",
  "sessionId": "s_abc",
  "workflowId": "chat-s_abc",
  "stepId": "step2_search_web",
  "eventType": "TOOL_RESULT",
  "text": "web_search 汇总：生产 p95 变慢常见原因包括连接池耗尽、慢查询、外部依赖抖动；建议先看 HikariCP 指标和慢查询证据。",
  "importance": 0.6,
  "createdAt": 1768305686617,
  "evidenceRef": {
    "sourceType": "TOOL",
    "eventType": "TOOL_RESULT",
    "ref": {
      "toolName": "web_search",
      "stepId": "step2_search_web",
      "rawRef": "data/tool-raw/chat-s_abc/step2_search_web.json"
    }
  }
}
```

### 3.5 FactItem（结构化事实/偏好/约束）
特点：**upsert**（按 key 合并更新）、可删除、强治理。

建议字段：
- `id`
- `ownerId`（通常是 userId）
- `key`：canonical key（如 `env.db`、`pref.language`、`constraint.no_side_effects`）
- `valueJson`：字符串或 JSON
- `confidence`：0~1
- `status`：`CANDIDATE|CONFIRMED|REVOKED`
- `source`：`USER_EXPLICIT|DERIVED|TOOL`
- `updatedAt`
- `evidenceRef`：引用原始来源（见下节）

`status` 的含义（生命周期/治理）：
- `CANDIDATE`：候选事实（未确认/不稳定/可能会变）。默认不注入 prompt，只用于内部推理或用于触发后续澄清确认。
  - 例：从工具/推断得到的“可能原因是连接池耗尽”。
- `CONFIRMED`：已确认事实（可稳定复用）。默认允许注入 prompt，作为长期记忆影响后续 workflow。
  - 例：用户明确说“生产环境”“用 MySQL + HikariCP”“以后回答用中文”。
- `REVOKED`：已撤销/已过期/明确不再成立。必须从检索与注入中排除，但保留记录用于追溯与避免反复写入同一错误事实。
  - 例：用户更正“不是 MySQL，是 PostgreSQL”；或要求“忘记刚才那条偏好”。

`source` 的含义（来源/可信度策略）：
- `USER_EXPLICIT`：用户显式表达（“记住/我就是这样/以后都这样/我们用 X”）。通常最可信，适合直接写入长期事实（多为 `CONFIRMED`）。
- `DERIVED`：系统从上下文推断/归纳（不一定 100% 对）。建议默认落为 `CANDIDATE`，需要后续确认后才升级为 `CONFIRMED`。
- `TOOL`：来自工具结果（web_search/kb_search/metrics 等）。可能是外部信息或当次结论，建议保存时附带 `evidenceRef/rawRef`，并默认落为 `CANDIDATE`（或经确认后再 `CONFIRMED`）。

注入规则（MVP 建议）：
- 只有 `status=CONFIRMED` 的 fact 才能进入 prompt 的 “Facts/Constraints” 段；`CANDIDATE` 不直接注入（可用于 ASK_USER 澄清）；`REVOKED` 永不注入且不参与召回。

### 3.6 EvidenceRef（与 ExecutionEventLog 的关联方式）
核心原则：**派生数据不要复制 raw，存引用**。

这里不使用 `evidenceId` 之类的间接引用，而是把 evidence 的“来源类型 + 事件类型 + ref 内容”直接写全，并且保持结构尽量简单。

字段（最小集合）：
- `sourceType`：来源类别（建议枚举）
- `eventType`：事件类型（建议复用 `ExecutionEventType`）
- `ref`：一个小的 JSON 对象，直接放“来源内容的摘要/关键字段”（不要放大段 raw）

`sourceType`（建议枚举）：
- `USER`：来自用户输入/用户补充
- `TOOL`：来自工具调用结果
- `SYSTEM`：来自系统产生的事件（plan、状态变化等）
- `WEB`：来自公网 URL（如果未来做 web_fetch/citations）

`ref` 的约定（保持短小）：
- 当 `sourceType=USER`：`ref` 放用户原话/结构化输入（例如 `{ "message": "..." }`）
- 当 `sourceType=TOOL`：`ref` 放工具调用的关键结果（例如 `{ "toolName": "...", "stepId": "...", "rawRef": "...", "digestBullets": [...] }`）
- 当 `sourceType=WEB`：`ref` 放 `{ "url": "...", "title": "..." }`
- 当 `sourceType=SYSTEM`：`ref` 放最小必要字段（例如 `{ "note": "..." }`）

示例：

1) 用户回复作为证据：
```json
{"sourceType":"USER","eventType":"USER_REPLY_RECEIVED","ref":{"message":"最近发布后开始变慢"}}
```

2) 工具调用结果作为证据：
```json
{"sourceType":"TOOL","eventType":"TOOL_RESULT","ref":{"toolName":"web_search","stepId":"step2_search_web","rawRef":"data/tool-raw/chat-s_abc/step2_search_web.json","digestBullets":["可能原因：连接池耗尽、慢查询、外部依赖抖动"]}}
```

3) 公网 URL（可选）：
```json
{"sourceType":"WEB","eventType":"WEB_URL","ref":{"url":"https://example.com/doc","title":"Example Doc"}}
```

### 3.7 存储映射（业界常见做法，便于落地）
这里给一份“常见可落地”的映射方式：结构化数据进关系库、语义检索进向量库；两者用同一个 `id` 关联。

- `memory_session_memory`（upsert）
  - `owner_id`（userId 或 sessionId）
  - `session_id`
  - `messages_json`
  - `initial_messages_json`
  - `recent_messages_json`
  - `middle_summary_json`（包含 bullets/pendingClarifications/constraints）
  - `version`、`updated_at`
  - `last_event_cursor_json`（增量处理游标）
- `memory_fact`（upsert by `owner_id + key`）
  - `owner_id`
  - `key`
  - `value_json`
  - `confidence`、`status`、`source`
  - `updated_at`
  - `evidence_ref_json`
- `memory_episodic`（append-only）
  - `id`（全局唯一）
  - `owner_id`、`session_id`
  - `workflow_id`、`step_id`、`event_type`
  - `text`（已脱敏/截断，用于检索）
  - `importance`、`created_at`
  - `evidence_ref_json`
  - `vector_id`（可与 `id` 相同）
- 向量库（Qdrant 等）
  - point id：`vector_id`
  - vector：embedding(text)
  - payload(metadata)：`owner_id/session_id/event_type/workflow_id/created_at/importance`

## 4. 以 ExecutionEventLog 为事件源（Source of Truth）

### 4.1 为什么用它
- 统一：Planner/Tool/Generate/AskUser 都已经在事件流里表达
- 可扩展：后续增加更多事件类型不影响 Memory 主流程
- 低侵入：业务逻辑不需要到处加 “写记忆” 代码

### 4.2 Memory 系统只做“派生数据”
- Session Memory：从事件流提炼“会话快照”
- Episodic Memory：从事件流提炼“可检索片段索引”
- Fact Memory：从事件流/用户显式指令提炼“结构化事实”

### 4.3 数据边界：EventLog vs Memory Stores
你提到的关键点是：**EventLog 是原始日志，不要和 Memory 混在同一份数据里**。这里明确边界：

- `ExecutionEventLog`：原始日志（append-only）
  - 存什么：发生的事件本体（plan、tool、ask_user、generate、error…）以及必要的 payload/rawRef
  - 用来做什么：排查/复盘/回放；也作为 Memory 的“上游原料”
  - 不用来做什么：不直接作为 prompt 的最终上下文形态；不承担 upsert/治理/检索索引的职责

- Memory Stores（Session/Episodic/Fact）：独立派生数据（应用数据）
  - 存什么：为 prompt 注入而准备的“可控数据结构”（SessionMemory、EpisodicMemoryEntry、FactItem）
  - 用来做什么：upsert（session/fact）、索引检索（episodic）、预算控制、注入策略
  - 依赖关系：`MemoryWriter` 从 EventLog（或 event append hook）消费并写入这些 stores；`MemoryRetriever` 只读这些 stores 组装 `MemoryContext`。需要溯源时，Memory 记录通过 `EvidenceRef` 回指 EventLog/rawRef。

## 5. 分层检索策略（可执行规则）

输入：`(userId?, sessionId, message, context, metadata)`

输出：用于 prompt 的 `MemoryContext`（分段注入）。

### 5.1 基础策略（推荐默认）
1) **注入 Fact Memory（常驻）**
   - 目的：偏好/约束先行，稳定事实减少重复追问。
2) **注入 L1 Middle Summary（`SessionMemory.middleSummary`）**
   - 目的：快速给模型一个“我们聊到哪了”的状态快照。
3) **注入 L0 Recent**
   - 目的：覆盖“最近发生的事情”与临近上下文（含最近工具摘要）。
4) **按需启用 L2 Semantic**
   - 触发条件（任一满足即可）：
     - 当前问题明显需要历史案例/远处知识（例如“上次你怎么建议的？”）
     - L1/L0 不足（计划为 MULTI_STEP 且有检索/工具需求）
     - 需要证据引用（例如生成 citations）

### 5.2 Budget（上下文预算）
为避免“记忆越做越长”，每层固定预算（MVP 可先按字符/条数）：
- Fact：最多 10 条（短句）
- L1 summary：最多 1500~2500 字符
- L0 recent：最多最近 6~12 条“关键片段”
- L2 semantic：召回 10~30 → 压缩为 3~8 条 bullets

> 后续可升级为 token 预算，并支持模型自适应压缩。

## 6. 实施方案（模块化，低侵入）

### 6.1 核心模块
1) `MemoryWriter`（事件消费 → 派生数据写入）
   - 输入：`ExecutionEvent`（来自 EventLog 文件/或 event append hook）
   - 输出：
     - 更新 `SessionMemoryStore`
     - 写入 `EpisodicIndexStore`
     - 更新 `FactStore`

2) `MemoryRetriever`（按层组装 → 输出 MemoryContext）
   - 输入：`ChatRequest` + `context budget`
   - 输出：`MemoryContext`（按段：constraints、profileFacts、middleSummary、recent、semantic）

3) `ChatContextBuilder` 作为唯一注入点
   - `ChatContextBuilder` 组装最终上下文时调用 `MemoryRetriever`
   - 这样对 Planner/Executor 侵入最小

### 6.2 存储（先不定死，按里程碑推进）
MVP 可以先做：
- Session Memory：文件/内存（按 sessionId）
- Episodic Index：先只做“倒排/关键词”或跳过向量（先跑通链路）
- Fact：文件/内存

当需要更强检索时：
- Session/Fact：MySQL（upsert、可删除、审计）
- Episodic：向量库（Qdrant）+ MySQL 元数据

### 6.3 是否需要调用 LlmService？
结论：**可以不依赖 LLM 跑通 MVP，但要做 “middle summary / fact 抽取 / semantic 压缩” 时，LLM 会显著提升效果**。

建议按能力分两档（都保留开关/降级）：

**A. 无 LLM（Heuristic-only，先跑通链路）**
- `Recent (L0)`：直接从事件/对话窗口截取（字符截断）
- `Middle Summary (L1)`：规则拼装（目标/已确认事实/待确认问题）+ 简单拼接截断
- `Fact Memory`：只写 `USER_EXPLICIT`（例如识别“记住：xxx/以后都xxx/我用的是xxx”这类指令）
- `Semantic (L2)`：先做关键词/倒排检索 + 固定条数截断（不做 embedding）

**B. LLM-assisted（推荐）**
- `Middle Summary (L1)`：LLM 根据 “现有 Middle Summary + 新增事件窗口” 输出新 Middle Summary（结构化 JSON）
- `Fact Memory`：LLM 抽取候选事实（`CANDIDATE`），必要时在后续通过 ASK_USER 确认升级为 `CONFIRMED`
- `Semantic (L2)`：LLM 对召回片段做压缩/去重/组织成可注入 bullets（并保留引用 evidenceRef）

当 LLM 不可用（`llm.enabled=false` 或 provider 不完整）时：
- MemoryRetriever 直接降级为 A 档逻辑（不影响主流程可用性）。

### 6.4 LLM Prompts（建议模板，强约束 JSON）
说明：本项目已有统一入口 `LlmService.chatCompletions(system, user)`，Prompt 建议 **只要求输出 JSON（不输出推理过程）**，便于解析、落库与回放。

#### 6.4.1 Middle Summary 更新（SessionMemory.middleSummary Upsert）
System（固定）：
```
You are a memory compiler for a chat agent.
Return ONLY valid JSON. No prose. No markdown.
Do NOT include chain-of-thought.
```
User（模板，拼入变量）：
```
Update the session middle summary using the existing middle summary and the new events.
Keep it short and actionable.

CONSTRAINTS:
- bullets: 6-10 items max, each <= 120 chars
- pendingClarifications: 0-5 items
- constraints: 0-10 items (include hard constraints and session scope/decisions, in natural language)

INPUT:
sessionId: {{sessionId}}
existingMiddleSummary: {{existingMiddleSummaryJsonOrEmpty}}
newEvents: {{recentEventWindowJson}}

OUTPUT JSON SCHEMA:
{
  "bullets": ["..."],
  "pendingClarifications": ["..."],
  "constraints": ["..."]
}
```

#### 6.4.2 Fact 抽取（候选/确认/撤销）
用途：从用户输入中抽取 **可治理** 的事实/偏好/约束，并标注来源与状态（默认候选）。

System：
```
You extract structured facts and preferences for a memory system.
Return ONLY valid JSON. No prose. No markdown.
```
User（模板）：
```
Extract facts/preferences/constraints from the latest user message and context.
Do NOT invent facts. Prefer USER_EXPLICIT.
If the user corrects a previous fact, emit a REVOKED for the old key/value and a CONFIRMED for the new one.

INPUT:
sessionId: {{sessionId}}
userMessage: {{userMessage}}
context: {{contextJson}}
knownFacts: {{knownFactsJsonOrEmpty}}

OUTPUT JSON SCHEMA:
{
  "facts": [
    {
      "key":"pref.language|env.db|constraint.no_side_effects|...",
      "value":"string or json",
      "confidence":0.0-1.0,
      "status":"CANDIDATE|CONFIRMED|REVOKED",
      "source":"USER_EXPLICIT|DERIVED|TOOL",
      "evidenceRef": {"sourceType":"USER|TOOL|SYSTEM|WEB","eventType":"...","ref":{...}}
    }
  ]
}
```

#### 6.4.3 Semantic 召回结果压缩（Episodic → Prompt Bullets）
用途：对召回的 episodic 片段去重、压缩成少量可注入 bullets，并保留引用。

System：
```
You summarize retrieved memory snippets for a chat agent.
Return ONLY valid JSON. No prose. No markdown.
```
User（模板）：
```
Given the user query and retrieved episodic items, produce a compact memory pack for prompt injection.
Keep 3-8 bullets. Each bullet must have an evidenceRef pointing to the source snippet.

INPUT:
query: {{query}}
retrieved: {{episodicItemsJson}}

OUTPUT JSON SCHEMA:
{
  "bullets":[
    {"text":"...","score":0.0-1.0,"evidenceRef":{"sourceType":"USER|TOOL|SYSTEM|WEB","eventType":"...","ref":{...}}}
  ]
}
```

## 7. 里程碑（建议 3 步走）

### Milestone 1：SessionMemory（L0+L1）
- 目标：多轮对话不重复追问、上下文稳定压缩
- 输出：`SessionMemory.middleSummary` 可更新；`Recent` 注入可控

### Milestone 2：Episodic Memory（L2 Semantic）最小可用
- 目标：能按 query 召回“历史工具结果/结论”
- 输出：建立最小索引（先关键词/后向量）+ 压缩注入

### Milestone 3：Fact Memory（结构化事实/偏好）
- 目标：支持显式“记住/偏好/约束”，跨 workflow 生效
- 输出：fact upsert + forget（接口可后置）

## 8. 开关与安全（默认保守）

建议配置开关（默认关闭敏感项）：
- `memory.enabled`
- `memory.session.enabled`
- `memory.episodic.enabled`
- `memory.fact.enabled`
- `memory.privacy.redact.enabled`
- `memory.privacy.allow-llm-prompts=false`（默认不允许写入 prompt/响应）

## 9. 未决问题（需要你确认）

1) 记忆主键：只用 `sessionId` 还是 `userId + sessionId`？
2) 记忆范围：Episodic 是否允许跨 session（同 userId）召回？
3) 删除策略：是否要支持 “forget session / forget fact”？
