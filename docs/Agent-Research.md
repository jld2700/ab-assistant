# Agent 系统调研报告

## 概述

本文档汇总了对现代 Agent 系统的深度调研，包括 SubAgent 架构、信息完整性与置信度机制、以及 Plan-Act Loop 终止判断机制。

---

## 一、SubAgent 架构调研

### 1.1 什么是 SubAgent?

**SubAgent** 是一个能够独立规划、执行、反馈的完整 Agent，被主 Agent 委托处理特定子任务。

**SubAgent vs Tool 的关键区别**:

| 维度 | Tool | SubAgent |
|------|------|----------|
| 复杂度 | 简单函数调用 | 完整 Agent (规划+执行) |
| 推理能力 | 无 | 有 (可自己规划) |
| 工具调用 | 不调用工具 | 可以调用工具 |
| 返回结果 | 直接结果 | 处理后的答案 |
| 成本 | 低 | 高 |
| 适用场景 | 确定、简单的操作 | 复杂、模糊的任务 |

### 1.2 业界最佳实践

#### AutoGen (Microsoft)

多 Agent 对话框架，支持 handoff 模式：
- Manager 负责任务分解和分配
- Worker 执行具体任务
- Agent 之间可以对话和 handoff

#### LangGraph

Subgraph 嵌套，支持多 Agent 工作流：
- 将复杂 Agent 拆分为多个 subgraph
- 每个 subgraph 可以独立运行
- 支持状态管理和循环

#### OpenAI Swarm

轻量级 Agent 编排，专注 handoff 机制：
- 简洁的 API 设计
- Agent 之间平滑切换
- 适合构建简单的多 Agent 系统

#### CrewAI

Hierarchical 模式，Manager + Workers：
- 明确的层级结构
- Manager 协调多个 Worker
- 适合项目管理和协调工作流

### 1.3 四种核心模式

#### 1. Manager-Worker (分层式)

```
Manager
  ├── Worker 1 (任务 1)
  ├── Worker 2 (任务 2)
  └── Worker 3 (任务 3)
```

- Manager 负责任务分解和分配
- Worker 执行具体任务
- 适合: 项目管理、协调工作流

#### 2. Specialist (专家式)

```
Orchestrator
  ├── Legal Expert
  ├── Financial Expert
  └── Technical Expert
```

- 不同领域专家 Agent
- Orchestrator 路由到合适的专家
- 适合: 多领域问题 (法律、财务、技术)

#### 3. Debate (辩论式)

```
Agent A ──┐
           ├─> Discussion ─> Consensus
Agent B ──┘
```

- 多个 Agent 讨论/辩论
- 通过讨论产生更优解
- 适合: 复杂推理、决策

#### 4. Generator-Critic (生成-批评)

```
Generator ──> Output ──> Critic ──> Feedback ──> Generator
     ↑                                           │
     └───────────────────────────────────────────┘
```

- 生成器产生结果
- 批评家评审并反馈
- 适合: 内容创作、代码生成

### 1.4 AB Assistant SubAgent 设计

**核心理念**: 主 Agent 负责高层思考，将复杂任务拆分后，自己处理简单部分，委托 SubAgent 处理专业部分

```
┌─────────────────────────────────────────────────────────┐
│                    Main Agent (主 Agent)                 │
│  职责:                                                   │
│  - 理解用户意图                                          │
│  - 高层任务分解                                          │
│  - 决定: 自己做 vs 委托 SubAgent                         │
│  - 整合所有结果，生成最终答案                            │
└─────────────────────────────────────────────────────────┘
                          │
          ┌───────────────┼───────────────┐
          ↓               ↓               ↓
    ┌──────────┐   ┌──────────┐   ┌──────────┐
    │ 自己处理  │   │SubAgent1 │   │SubAgent2 │
    │ (简单任务)│   │(专家1)   │   │(专家2)   │
    └──────────┘   └──────────┘   └──────────┘
```

**初始 SubAgent**:

1. **Research Agent**: 信息收集、web 搜索、数据分析
2. **API Agent**: API 调用、第三方服务集成、数据获取
3. **Data Agent**: 数据库查询、数据分析、报告生成

---

## 二、信息完整性与置信度机制调研

### 2.1 Multi-hop Retrieval（多跳检索）

**定义**: 基于前一步检索结果继续检索，逐步深入挖掘信息。

**典型场景**:
- "Java 性能优化的最新实践" → 第1跳搜索最新版本 → 第2跳搜索具体优化技巧
- "Kubernetes vs Docker 差异" → 第1跳分别搜索 → 第2跳搜索对比分析

**业界实践**:
- 热插拔多跳检索（HotpotQA）
- 迭代查询优化
- 信息融合与综合

### 2.2 Query Completion & Iterative Retrieval（查询补全与迭代检索）

**定义**: 根据执行结果动态调整查询策略，迭代优化检索质量。

**典型技术**:
- **Query Rewriting**: 将用户查询改写为更适合检索的形式
- **Query Expansion**: 扩展查询关键词（同义词、相关概念）
- **Query Decomposition**: 将复杂查询拆解为多个子查询
- **Result-Based Refinement**: 根据检索结果补充/修正查询

### 2.3 Planning Validation & Redundancy（规划层验证与冗余）

**定义**: 通过冗余执行和交叉验证提升规划可靠性。

**典型策略**:
- **Parallel Plan Generation**: 多个 Planner 并行生成计划，择优或合并
- **Cross-Validation**: 多个 Agent 独立执行，对比结果
- **Self-Consistency**: LLM 多次采样，选择一致度最高的结果
- **Redundant Execution**: 关键步骤多次执行，验证一致性

### 2.4 Confidence Evaluation（置信度评估）

**定义**: 对检索结果和 LLM 输出进行置信度量化，支持后续决策。

**典型指标**:
- **Retrieval Scores**: BM25、向量相似度、检索排序分数
- **Model Uncertainty**: LLM 输出的熵值（Entropy）、log-probability
- **Reranking**: 对检索结果重排序（Cross-Encoder、LLM-based）
- **Self-Evaluation**: LLM 自我评估输出质量（给出分数/评级）

### 2.5 融合策略

| 阶段 | 功能 | 优先级 | 预计复杂度 | 收益 |
|------|------|--------|------------|------|
| 1 | 基础置信度评估 | **高** | 低 | 中-高 |
| 2 | Multi-hop Retrieval | 中 | 中 | 高 |
| 3 | Query Completion | 中 | 高 | 中-高 |
| 4 | Planning Validation | 低 | 高 | 中 |

**推荐路径**: 先实现阶段 1（置信度评估），验证效果后再决定是否继续后续阶段。

---

## 三、Plan-Act Loop 与终止判断机制调研（Claude Code）

### 3.1 Claude Code 核心架构

**关键设计**: LLM 自然终止 + 硬限制安全网

```python
async function* agentLoop(messages, systemPrompt, tools) {
    # 1. 调用 LLM
    assistant_messages = []
    for event in callModel(messages, systemPrompt, tools):
        yield event
        if event.type == "assistant":
            assistant_messages.append(event)

    # 2. 提取工具调用
    tool_calls = [msg for msg in assistant_messages
                  if msg.type == "tool_use"]

    # 3. 关键：如果没有工具调用，LLM 认为任务完成，自然终止
    if len(tool_calls) == 0:
        return  # 自然终止

    # 4. 执行工具并收集结果
    tool_results = []
    for tool_call in tool_calls:
        result = await executeTool(tool_call)
        tool_results.append(result)
        yield result

    # 5. 递归：用更新后的历史继续循环
    yield* agentLoop(
        messages + assistant_messages + tool_results,
        systemPrompt,
        tools
    )
}
```

### 3.2 终止机制的三个层次

| 层级 | 机制 | 说明 |
|------|------|------|
| **1. 自然终止** | LLM 自主决策 | 当 LLM 认为任务完成时，返回纯文本而非工具调用 |
| **2. 硬限制** | maxTurns / maxIterations | 防止无限循环的安全网 |
| **3. 软限制** | 上下文窗口 / Token 预算 | 资源约束 |

### 3.3 任务跟踪：TodoWrite 工具

Claude Code 使用 TODO 列表让 LLM 看到任务完成状态：

```json
{
  "todos": [
    {"id": "1", "content": "分析性能问题", "status": "completed"},
    {"id": "2", "content": "优化查询", "status": "in_progress"},
    {"id": "3", "content": "验证改进效果", "status": "pending"}
  ]
}
```

**作用**:
- 让 LLM 评估任务完成状态
- 防止模型在长对话中丢失目标
- 提供代理规划过程的透明度

### 3.4 关键设计哲学

1. **简单性优于复杂性**: 单线程循环而非复杂的多代理编排
2. **自然终止为主**: LLM 自主决策是否完成任务
3. **硬限制为辅**: maxTurns 作为安全网，而非主要终止机制
4. **人工监督**: 实时中断、权限系统
5. **透明性**: TODO 列表、全面的日志记录

### 3.5 Plan-Then-Act vs Plan-Act Loop

**Plan-Then-Act（现有架构）**:
```
Planner (LLM) → 一次性生成完整 Plan → Executor → 顺序执行 → 结果

问题：
1. Planner 无法预知后续步骤的结果
2. 无法基于前一步结果调整后续计划
3. 无法提前终止（即使已获得足够信息）
```

**Plan-Act Loop（目标架构）**:
```
while (true):
  1. LLM 规划：基于当前状态决定下一步行动
  2. 执行行动：调用工具或 SubAgent
  3. 观察结果：收集执行结果
  4. LLM 判断：
     - 如果需要继续 → 调用工具 → 继续 loop
     - 如果任务完成 → 返回纯文本 → 终止

优势：
1. 每轮都基于最新状态决策
2. 可以提前终止（节省成本）
3. 可以动态调整策略
```

### 3.6 整合方案

#### 阶段 1: 基础 Plan-Act Loop（高优先级）

**核心组件**:
1. **LoopPlanner**: 让 LLM 决定下一步行动（CONTINUE 或 DONE）
2. **NextAction**: 数据结构，表示 LLM 的决策
3. **LoopExecutor**: 执行循环，处理终止逻辑

#### 阶段 2: TodoWrite 任务跟踪（中优先级）

**核心组件**:
1. **TodoWriteTool**: TODO 列表管理工具
2. **TodoItem**: TODO 项数据结构
3. 在 LoopPlanner 中注入 TODO 状态

#### 阶段 3: 智能终止优化（低优先级）

**核心功能**:
1. 完成度评估
2. 学习历史终止模式
3. 优化终止策略

---

## 四、2025 年前沿研究趋势

### 4.1 Budget-Aware Tool-Use (Nov 2025)

专注于扩展测试时计算和预算感知工具使用。

**来源**: [arXiv:2511.17006](https://arxiv.org/html/2511.17006v1)

### 4.2 EET: Experience-Driven Early Termination (2025)

引入经验驱动的早期终止方法，在保持任务性能的同时降低成本。

**来源**: [ResearchGate](https://www.researchgate.net/publication/399667066_EET_Experience-Driven_Early_Termination_for_Cost-Efficient_Software_Engineering_Agents)

### 4.3 Token-Budget-Aware LLM Reasoning (ACL 2025 Findings)

通过在提示中包含合理的 token 预算来压缩冗长的推理过程。

**来源**: [ACL Anthology](https://aclanthology.org/2025.findings-acl.1274/)

### 4.4 BAMAS: Structuring Budget-Aware Multi-Agent Systems (Nov 2025)

在预算约束下构建多代理系统的框架，联合优化 LLM 选择。

**来源**: [arXiv:2511.21572](https://arxiv.org/html/2511.21572v1)

### 4.5 CaRT: Contrastive Termination Framework

通过对比式训练教会 LLM "何时停止"：
- 构造成对轨迹：恰当终止 vs 过度搜索
- 让模型学习区分合理终止点
- 避免信息不足或过度浪费资源

---

## 五、关键参考文献

### SubAgent 架构
1. [AutoGen: Enabling Next-Gen LLM Applications](https://microsoft.github.io/autogen/)
2. [LangGraph: Building Stateful Agents with LLMs](https://langchain-ai.github.io/langgraph/)
3. [OpenAI Swarm: Lightweight Multi-Agent Orchestration](https://github.com/openai/swarm)
4. [CrewAI: Framework for orchestrating role-playing AI agents](https://www.crewai.com/)

### 置信度与质量保障
1. [HotpotQA: A Dataset for Diverse, Explainable Multi-hop Question Answering](https://arxiv.org/abs/1809.09600)
2. [Self-RAG: Learning to Retrieve, Generate, and Critique through Self-Reflection](https://arxiv.org/abs/2310.11511)
3. [ReAct: Synergizing Reasoning and Acting in Language Models](https://arxiv.org/abs/2210.03629)

### Plan-Act Loop 与终止判断
1. [Claude Code Agent Architecture: Single-Threaded Master Loop - ZenML LLMOps Database](https://www.zenml.io/llmops-database/claude-code-agent-architecture-single-threaded-master-loop-for-autonomous-coding)
2. [Claude Code: A Simple Loop That Produces High Agency | Medium](https://medium.com/@aiforhuman/claude-code-a-simple-loop-that-produces-high-agency-814c071b455d)
3. [MINT: Evaluating LLMs in Multi-turn Interaction with Tools - arXiv](https://arxiv.org/abs/2309.10691)
4. [Executable Code Actions Elicit Better LLM Agents (CodeAct) - arXiv](https://arxiv.org/html/2402.01030v4)
5. [Claude Code: Best practices for agentic coding - Anthropic Engineering](https://www.anthropic.com/engineering/claude-code-best-practices)

---

## 六、总结与建议

### 6.1 当前 AB Assistant 系统状态

| 功能 | 支持状态 | 说明 |
|------|----------|------|
| SubAgent 基础架构 | ✅ 已完成 | 数据模型、注册表、执行逻辑已实现 |
| Planner 集成 | ✅ 已完成 | LLM 可生成 SUB_AGENT 步骤 |
| 事件系统 | ✅ 已完成 | SubAgent 生命周期可观测 |
| 置信度评估 | ❌ 未实现 | SubAgentResult 有字段但未使用 |
| Multi-hop Retrieval | ❌ 未实现 | 单次 tool call，无链式检索 |
| Query Completion | ❌ 未实现 | 无查询重写和迭代优化 |
| Planning Validation | ❌ 未实现 | 单 Planner，无冗余验证 |
| Plan-Act Loop | ❌ 未实现 | 当前是 Plan-Then-Act 模式 |

### 6.2 实施优先级

**第一优先级** (核心架构改造):
1. Plan-Act Loop（替代现有 Plan-Then-Act）
2. 基础置信度评估

**第二优先级** (增强功能):
1. Multi-hop Retrieval
2. TodoWrite 任务跟踪

**第三优先级** (高级优化):
1. Query Completion
2. Planning Validation
3. 智能终止优化

### 6.3 设计原则

1. **简单性优于复杂性**: 从简单的方案开始，逐步增加复杂度
2. **自然终止为主**: 让 LLM 自主决策，硬限制作为安全网
3. **渐进式迁移**: 新旧架构可以共存，逐步切换
4. **可观测性优先**: 所有关键决策都应该有事件记录
5. **成本意识**: 通过提前终止和智能决策减少不必要的 LLM 调用
