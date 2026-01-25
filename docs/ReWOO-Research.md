# ReWOO 框架调研报告

## 目录
- [概述](#概述)
- [工作原理](#工作原理)
- [HotpotQA 基准测试](#hotpotqa-基准测试)
- [与 ReAct 对比](#与-react-对比)
- [核心优势](#核心优势)
- [适用场景](#适用场景)
- [局限性](#局限性)
- [Prompt 示例](#prompt-示例)
- [参考资料](#参考资料)

---

## 概述

**ReWOO** (Reasoning WithOut Observation) 是一种 AI Agent 推理框架，由 Binfeng Xu 等人在 2023 年提出（[arXiv:2305.18323](https://arxiv.org/abs/2305.18323)）。该框架通过将**推理过程与外部观察解耦**来提升 LLM 的效率和准确性。

### 核心思想

传统 ALM（Augmented Language Models）系统如 ReAct 采用 **思考→行动→观察** 的循环模式，每一步都需要调用 LLM，导致大量 token 消耗。ReWOO 则将推理过程与工具执行分离，通过一次性规划 + 批量执行 + 综合求解的方式大幅降低 token 使用。

---

## 工作原理

ReWOO 采用 **Plan-Work-Solve** 三阶段架构：

```
┌─────────────────────────────────────────────────────────────────┐
│                         ReWOO 架构                              │
├─────────────────────────────────────────────────────────────────┤
│                                                                 │
│   ┌─────────┐    ┌─────────┐    ┌─────────┐                    │
│   │ Planner │ -> │ Worker  │ -> │ Solver  │                    │
│   │         │    │         │    │         │                    │
│   │  规划   │    │  执行   │    │  求解   │                    │
│   └─────────┘    └─────────┘    └─────────┘                    │
│                                                                 │
│   Plan: E1[tool:query], E2[tool:query], ...                     │
│   Evidence: E1 = ..., E2 = ..., ...                             │
│   Answer: ...                                                   │
└─────────────────────────────────────────────────────────────────┘
```

### 1. Planner（规划器）

基于用户请求生成完整的执行计划，输出 Plan-Evidence 对：

```
Plan:
1. E1[Google: current weather in New York tomorrow]
2. E2[Google: current weather in Chicago tomorrow]
3. E3[Google: current weather in Milwaukee the day after]
```

### 2. Worker（执行器）

执行计划中的所有工具调用，收集证据：

```
Evidence:
E1 = New York: 45°F, cloudy
E2 = Chicago: 38°F, rainy
E3 = Milwaukee: 35°F, sunny
```

### 3. Solver（求解器）

综合计划和证据，生成最终答案：

```
Answer: Based on the weather data, you should pack layers for New York (45°F),
bring a rain jacket for Chicago (38°F, rainy), and prepare for colder conditions
in Milwaukee (35°F).
```

---

## HotpotQA 基准测试

**HotpotQA** 是一个大规模问答数据集，专门用于测试 AI 模型的**多跳推理**能力，也是 ReWOO 论文中使用的主要评估基准。

### 核心特点

| 特点 | 说明 |
|------|------|
| **规模** | 113,000 个基于 Wikipedia 的问答对 |
| **多跳推理** | 90%+ 问题需要跨越多个文档推理 |
| **自然问题** | 问题设计自然、多样化 |
| **可解释性** | 包含支持事实的句子级标注 |

### 什么是多跳推理？

```
单跳问题:
"北京是中国的首都吗？"
→ 只需查找一个事实

多跳问题 (HotpotQA):
"出演《盗梦空间》的男演员中，谁获得了奥斯卡奖？"
→ 第1跳: 查找《盗梦空间》演员表
→ 第2跳: 筛选男演员
→ 第3跳: 查询哪些人获得过奥斯卡奖
```

### 问题类型

1. **Bridge 问题**: 通过"桥梁"实体连接两个文档
   - 示例: "电影《阿凡达》的导演还执导过哪部电影？"
   - 需要先找到导演，再找其其他作品

2. **Comparison 问题**: 比较多个实体的属性
   - 示例: "《阿凡达》和《泰坦尼克号》哪部票房更高？"
   - 需要分别查询两部电影的数据再比较

### 为什么 HotpotQA 适合测试 ReWOO？

HotpotQA 需要**多步规划 + 多次工具调用**，这正是 ReWOO 优化的场景：

| 框架 | HotpotQA 处理方式 | Token 消耗 |
|------|------------------|-----------|
| ReAct | 每跳都需要 LLM 思考 → 行动 → 观察 | 10,000 tokens |
| ReWOO | 一次性规划所有跳，批量执行 | 2,000 tokens |

**优势**:
- 减少重复的上下文传递
- 可并行执行独立的查询
- 避免工具调用时的冗余思考

### 相关资源

- [HotpotQA 官网](https://hotpotqa.github.io/)
- [原始论文: HotpotQA: A Dataset for Diverse, Explainable Multi-hop Question Answering](https://arxiv.org/abs/1809.09600)
- [Hugging Face 数据集](https://huggingface.co/datasets/mteb/hotpotqa)
- [Multi-Hop QA Benchmark 介绍](https://www.emergentmind.com/topics/hotpotqa-benchmark)

---

## 与 ReAct 对比

### Token 消耗对比

| 框架 | Token 使用 | HotpotQA 准确率 |
|------|-----------|-----------------|
| ReAct | 10,000 tokens | 40.8% |
| ReWOO | 2,000 tokens | 42.4% |

**ReWOO 约节省 80% 的 token，同时准确性提升 1.6%**

### 执行流程对比

```
ReAct 循环（k轮）:
T1 -> A1 -> O1 -> T2 -> A2 -> O2 -> ... -> Tk -> Ak -> Ok
(每轮都与 LLM 交互，历史上下文不断累积)

ReWOO 单次:
Plan -> Work -> Solve
(仅首次和末次与 LLM 交互)
```

### Token 计算公式

**ReAct:**
```
Total = k × (Q + C + S) + Σ(j=1 to k-1) [(k-j) × (Tj + Aj + Oj)]
```

**ReWOO:**
```
Total = (Q + C + S) + Σ(i=1 to n) (Pi + Ei) + (Q + C + S + ΣP-E)
```

其中：
- Q: 问题
- C: 上下文
- S: 系统 prompt
- T: 思考
- A: 行动
- O: 观察
- P: 计划
- E: 证据

---

## 核心优势

| 优势 | 说明 |
|------|------|
| **Token 效率** | 约 80% 的 token 节省 |
| **成本降低** | 大幅降低 API 调用成本 |
| **鲁棒性** | 工具失败时不会陷入无限循环 |
| **模型卸载** | 可将推理能力从 175B GPT3.5 卸载到 7B LLaMA |
| **并行执行** | Worker 阶段可并行调用多个工具 |
| **透明度** | 推理过程清晰可追溯 |

---

## 适用场景

### ✅ 适合场景

| 场景 | 说明 |
|------|------|
| **批处理任务** | 多个独立任务批量执行 |
| **结构化查询** | 问题类型可预测、需求明确 |
| **已知需求** | 工具和执行路径相对固定 |
| **成本敏感场景** | 需要降低 LLM 调用成本 |

### ❌ 不适合场景

| 场景 | 说明 |
|------|------|
| **探索性任务** | 需要创造性探索和试错 |
| **调试代码** | 迭代式问题解决，计划易变 |
| **未知未知数** | 无法预先规划所有步骤 |
| **实时交互** | 需要根据用户反馈即时调整 |

---

## 局限性

1. **严重依赖 Planner 能力**：初始规划错误会影响整个执行链
2. **缺乏动态调整**：执行过程中无法根据反馈调整计划
3. **复杂任务适应性差**：对于高度动态的任务表现不佳
4. **顺序执行依赖**：某些步骤必须依赖前序结果时，无法充分并行

---

## Prompt 示例

### Planner Prompt

```markdown
# 任务规划

你是一个任务规划专家。对于给定的用户请求，你需要制定一个详细的执行计划。

## 可用工具:
- GoogleSearch: 用于搜索网络信息
- LLM: 用于文本推理和分析
- Calculator: 用于数学计算
- WeatherAPI: 用于查询天气信息

## 输出格式:
请按照以下格式输出计划:

Plan:
1. E1[工具名:具体查询内容]
2. E2[工具名:具体查询内容]
3. E3[工具名:具体查询内容]
...

## 示例:

用户请求: "帮我规划从纽约到芝加哥的旅行，包括两地明天的天气"

Plan:
1. E1[WeatherAPI: weather in New York tomorrow]
2. E2[WeatherAPI: weather in Chicago tomorrow]
3. E3[GoogleSearch: travel tips from New York to Chicago]
4. E4[GoogleSearch: transportation options NYC to Chicago]

---

现在请为以下用户请求制定计划:

用户请求: {user_query}
```

### Worker Prompt

```markdown
# 证据收集

你是一个工具执行专家。根据给定的计划，执行所有工具调用并收集证据。

## 计划:
{plan}

## 执行工具调用:
对于计划中的每一项 E[i]，调用相应工具并获取结果。

## 输出格式:
Evidence:
E1 = [工具执行结果]
E2 = [工具执行结果]
E3 = [工具执行结果]
...
```

### Solver Prompt

```markdown
# 问题求解

你是一个综合分析专家。基于给定的计划和收集的证据，为用户提供准确的答案。

## 原始问题:
{user_query}

## 执行计划:
{plan}

## 收集的证据:
{evidence}

## 任务要求:
1. 仔细分析所有证据
2. 综合考虑计划中的所有信息
3. 为用户提供清晰、准确的答案
4. 如果某些证据缺失或工具调用失败，请说明并提供部分答案

## 输出格式:
直接提供答案，无需再次重复计划和证据。
```

### 完整示例

```markdown
用户请求: "帮我了解人工智能在医疗领域的最新进展"

=== Planner 输出 ===
Plan:
1. E1[GoogleSearch: AI in healthcare latest advances 2024]
2. E2[GoogleSearch: artificial intelligence medical applications recent]
3. E3[GoogleSearch: AI diagnosis treatment breakthrough]

=== Worker 输出 ===
Evidence:
E1 = Recent advances include AI-powered diagnostic tools, drug discovery, and personalized medicine...
E2 = Medical AI applications include radiology analysis, pathology, and clinical decision support...
E3 = Breakthrough areas: cancer detection, cardiovascular disease prediction, rare disease diagnosis...

=== Solver 输出 ===
基于收集的信息，人工智能在医疗领域的最新进展主要集中在以下几个方面:

1. **诊断工具**: AI在影像诊断方面取得重大突破，包括放射科和病理科分析

2. **药物发现**: 机器学习加速新药研发流程，缩短研发周期

3. **个性化医疗**: 基于患者数据的AI模型提供精准治疗方案

4. **临床决策支持**: AI助手帮助医生做出更准确的诊断和治疗决策

5. **疾病检测**: 在癌症检测、心血管疾病预测和罕见病诊断方面表现突出
```

---

## 实现框架

### LangChain 实现

```python
from langchain.prompts import PromptTemplate
from langchain.llms import OpenAI
from langchain.tools import Tool

# Planner
planner_prompt = PromptTemplate(
    template="For the following task, make plans that can solve the problem step by step...",
    input_variables=["task"]
)

# Worker (tool executor)
worker_tools = [
    Tool(name="Google", func=search_google),
    Tool(name="LLM", func=llm_generate),
    Tool(name="Calculator", func=calculate)
]

# Solver
solver_prompt = PromptTemplate(
    template="Based on the following plans and evidence, solve the original task...",
    input_variables=["plans", "evidence", "task"]
)
```

---

## 参考资料

### ReWOO 相关

1. **论文**: [ReWOO: Decoupling Reasoning from Observations for Efficient Augmented Language Models](https://arxiv.org/abs/2305.18323)
2. **GitHub**: [billxbf/ReWOO](https://github.com/billxbf/ReWOO)
3. **IBM**: [What is ReWOO?](https://www.ibm.com/think/topics/rewoo)
4. **IBM Tutorial**: [Building a ReWOO Reasoning Agent Using IBM Granite](https://www.ibm.com/think/tutorials/build-rewoo-reasoning-agent-granite)
5. **CSDN**: [Agent 系列之 ReWOO 框架解析](https://blog.csdn.net/letsgogo7/article/details/138259507)
6. **LangGraph**: [Reasoning without Observation Tutorial](https://langchain-ai.github.io/langgraph/tutorials/rewoo/rewoo/)

### HotpotQA 相关

7. **HotpotQA 官网**: [https://hotpotqa.github.io/](https://hotpotqa.github.io/)
8. **HotpotQA 论文**: [A Dataset for Diverse, Explainable Multi-hop Question Answering](https://arxiv.org/abs/1809.09600)
9. **Hugging Face 数据集**: [mteb/hotpotqa](https://huggingface.co/datasets/mteb/hotpotqa)
10. **Multi-Hop QA Benchmark**: [Emergent Mind 介绍](https://www.emergentmind.com/topics/hotpotqa-benchmark)

---

## 总结

ReWOO 通过 **Plan-Work-Solve** 三阶段架构，将推理与观察解耦，在保持或提升任务准确性的同时，实现了约 **80% 的 token 节省**。该框架特别适合任务类型可预测、需求明确的批处理场景，但对于需要动态调整的探索性任务则不太适用。

在选择 Agent 框架时，应考虑：
- **ReAct**: 适合动态、探索性任务
- **ReWOO**: 适合结构化、批处理任务

两者可以互补使用，根据具体场景选择最合适的方案。
