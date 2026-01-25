# A2A 与 Multi-Agents 技术调研报告

## 目录
- [概述](#概述)
- [A2A 协议详解](#a2a-协议详解)
- [Multi-Agents 架构模式](#multi-agents-架构模式)
- [主流框架对比](#主流框架对比)
- [实现原理](#实现原理)
- [落地方案](#落地方案)
- [最佳实践](#最佳实践)
- [参考资料](#参考资料)

---

## 概述

### 什么是 A2A？

**A2A (Agent-to-Agent)** 是由 Google 于 2025年4月9日发布的**开放式协议**，用于实现 AI 智能体之间的通信与协作。

### 核心价值

- **互操作性**：不同框架、不同厂商的 Agent 可以无缝协作
- **标准化**：为企业提供管理多 Agent 的标准化方法
- **开放性**：开源协议，50+ 技术合作伙伴共同参与

### Multi-Agents 发展历程

```
2023年
├── AutoGen 发布 - Microsoft
├── 单体 Agent 向多 Agent 协作演进
└── CrewAI 概念提出

2024年
├── 多 Agent 应用元年
├── LangGraph 发布 - 多 Agent 工作流编排
├── OpenAI Swarm 发布
├── MCP (Model Context Protocol) 发布
└── 企业级 Multi-Agent 落地实践

2025年
├── A2A 协议发布 (4月) - Google
├── 50+ 企业支持 A2A
├── AgentMaster: 首个同时实现 A2A + MCP 的系统
└── 企业智能体上岗元年
```

---

## A2A 协议详解

### 五大设计原则

| 原则 | 说明 |
|------|------|
| **Embrace agentic capabilities** | 以 Agent 自然、非结构化模态协作，不限制为"工具" |
| **Build on existing standards** | 基于 HTTP、SSE、JSON-RPC 等现有标准 |
| **Secure by default** | 企业级认证授权，与 OpenAPI 认证方案对等 |
| **Support for long-running tasks** | 支持从快速任务到数天深度研究的各种场景 |
| **Modality agnostic** | 支持文本、音频、视频等多种模态 |

### A2A 工作原理

```
┌─────────────────────────────────────────────────────────────┐
│                    A2A 通信架构                              │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│   ┌───────────┐                    ┌───────────┐           │
│   │  Client   │  ←── A2A Protocol ──→ │  Remote   │           │
│   │   Agent   │                    │   Agent   │           │
│   │           │  ←────────────────────→ │           │           │
│   └───────────┘                    └───────────┘           │
│         ↓                               ↓                  │
│   任务发起者                        任务执行者              │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

### 核心能力

#### 1. 能力发现 (Capability Discovery)

Agent 通过 **Agent Card** (JSON 格式) 宣告能力：

```json
{
  "agent_id": "hr-screening-agent",
  "name": "HR Candidate Screening Agent",
  "capabilities": [
    {
      "type": "resume_analysis",
      "description": "Analyzes resumes and extracts key qualifications"
    },
    {
      "type": "skill_matching",
      "description": "Matches candidate skills to job requirements"
    }
  ],
  "supported_modalities": ["text", "pdf"],
  "endpoints": ["https://api.example.com/agent"]
}
```

#### 2. 任务管理 (Task Management)

任务对象具有完整的生命周期：

```javascript
// 任务创建
{
  "task_id": "task_123",
  "title": "Find software engineer candidates",
  "status": "in_progress",
  "created_at": "2025-01-15T10:00:00Z",
  "updated_at": "2025-01-15T10:30:00Z",
  "artifacts": []  // 任务输出
}

// 长运行任务支持
{
  "task_id": "task_456",
  "status": "running",
  "progress": 45,
  "estimated_completion": "2025-01-15T18:00:00Z",
  "notifications": ["email", "webhook"]
}
```

#### 3. 协作消息 (Collaboration)

Agent 之间通过消息进行通信：

```json
{
  "message_id": "msg_789",
  "from_agent": "client_agent",
  "to_agent": "hr_screening_agent",
  "type": "context_update",
  "parts": [
    {
      "content_type": "text/plain",
      "content": "Here are the additional requirements..."
    },
    {
      "content_type": "application/json",
      "content": {"location": "San Francisco", "experience": "5+ years"}
    }
  ],
  "timestamp": "2025-01-15T11:00:00Z"
}
```

#### 4. 用户体验协商 (UX Negotiation)

支持多种 UI 能力协商：

```json
{
  "supported_ui": ["iframe", "web_form", "video_player"],
  "preferred_ui": "web_form",
  "capabilities": {
    "max_width": 800,
    "supports_file_upload": true
  }
}
```

### A2A vs MCP

| 维度 | A2A (Agent-to-Agent) | MCP (Model Context Protocol) |
|------|---------------------|------------------------------|
| **发布者** | Google (2025年4月) | Anthropic (2024年5月) |
| **定位** | Agent 之间通信 | Agent 访问工具和资源 |
| **架构** | 分布式多 Agent | 单 Agent + 工具 |
| **协作模式** | Agent-to-Agent | Agent-to-Tools |
| **适用场景** | 复杂多 Agent 协作 | 单 Agent 功能增强 |
| **互补性** | ✅ 可与 MCP 配合使用 | ✅ 可与 A2A 配合使用 |

**选择建议**：
- **简单集成，单 Agent** → MCP
- **复杂协作，多 Agent** → A2A
- **最佳实践** → A2A + MCP 组合

---

## Multi-Agents 架构模式

### 1. 层次化架构 (Hierarchical)

```
                    ┌─────────────────┐
                    │   Manager Agent │  ← 协调者
                    │   (Orchestrator) │
                    └────────┬─────────┘
                             │
           ┌─────────────────┼─────────────────┐
           ↓                 ↓                 ↓
    ┌──────────┐      ┌──────────┐      ┌──────────┐
    │ Research │      │  Writer  │      │  Review  │
    │  Agent   │      │  Agent   │      │  Agent   │
    └──────────┘      └──────────┘      └──────────┘
```

**特点**：
- 有明确的协调者
- 适合结构化任务
- 易于管理和监控

**示例框架**：LangGraph, AutoGen

### 2. 平等协作架构 (Flat / Peer-to-Peer)

```
┌──────────┐         ┌──────────┐         ┌──────────┐
│  Agent   │ ←───→  │  Agent   │ ←───→  │  Agent   │
│    A     │         │    B     │         │    C     │
└──────────┘         └──────────┘         └──────────┘
       ↑                                       ↑
       └───────────────┬───────────────────────┘
                       ↓
              消息总线 / 共享状态
```

**特点**：
- 无中心协调者
- 通过消息传递通信
- 更灵活，但管理复杂

**示例框架**：CrewAI

### 3. 混合架构 (Hybrid)

```
┌─────────────────────────────────────────────────────────┐
│                   Application Layer                     │
├─────────────────────────────────────────────────────────┤
│                                                           │
│   ┌───────────┐      ┌─────────────────────┐            │
│   │  Manager  │ ───→ │   Agent Registry    │            │
│   │   Agent   │      │   (服务发现)         │            │
│   └───────────┘      └─────────────────────┘            │
│         │                                                 │
│         ├────→ [Domain Agents] ───→ A2A Communication ←──┤
│         │         (领域专家)          (A2A 通信)          │
│         │                                                 │
└─────────┼─────────────────────────────────────────────────┘
          │
          ↓
┌─────────────────────────────────────────────────────────┐
│              Infrastructure Layer                        │
│  - Message Bus (消息总线)                                 │
│  - State Management (状态管理)                           │
│  - Tool Execution (工具执行)                             │
└─────────────────────────────────────────────────────────┘
```

---

## 主流框架对比

### 功能对比表

| 框架 | 开发者 | 架构模式 | A2A 支持 | 语言 | 特点 |
|------|--------|---------|---------|------|------|
| **AutoGen** | Microsoft | 层次化 | ⏳ 计划中 | Python | 多轮对话，代码执行 |
| **CrewAI** | CrewAI Inc. | 角色协作 | ⏳ 计划中 | Python | 角色定义清晰 |
| **LangGraph** | LangChain | 工作流图 | ✅ 支持 | Python/JS | 可视化编排 |
| **OpenAI Swarm** | OpenAI | 轻量协作 | ❌ | Python | 简单易用 |
| **Spring AI Alibaba** | Alibaba | 企业级 | ⏳ 规划中 | Java | 分布式，Nacos |

### 详细对比

#### AutoGen

**优势**：
- 成熟的多 Agent 对话机制
- 支持代码执行和人类介入
- 强大的错误恢复能力

**适用场景**：
- 需要多轮对话的复杂任务
- 需要代码生成和执行的场景

**官方资源**：[Microsoft AutoGen](https://microsoft.github.io/autogen/)

---

#### CrewAI

**优势**：
- 角色定义直观
- 任务委托机制完善
- 支持工具集成

**适用场景**：
- 明确角色分工的团队协作
- 内容创作、研究分析

**官方资源**：[CrewAI](https://www.crewai.com/)

---

#### LangGraph

**优势**：
- 图形化工作流编排
- 状态管理完善
- 与 LangChain 生态深度集成

**适用场景**：
- 需要可视化工作流设计
- 复杂的状态机场景

**官方资源**：[LangGraph Multi-Agent Workflows](https://blog.langchain.com/langgraph-multi-agent-workflows/)

---

#### OpenAI Swarm

**优势**：
- 轻量级，简单易用
- 适合快速原型开发
- OpenAI 官方支持

**适用场景**：
- 快速验证 Multi-Agent 概念
- 小规模协作任务

**官方资源**：[OpenAI Swarm GitHub](https://github.com/openai/swarm)

---

## 实现原理

### 核心组件

#### 1. Agent 定义

```python
from typing import List, Dict
from abc import ABC, abstractmethod

class Agent(ABC):
    def __init__(
        self,
        name: str,
        role: str,
        capabilities: List[str],
        tools: List[any] = None
    ):
        self.name = name
        self.role = role
        self.capabilities = capabilities
        self.tools = tools or []
        self.state = {}

    @abstractmethod
    async def process(self, message: Message) -> Message:
        """处理接收到的消息"""
        pass

    @abstractmethod
    def get_agent_card(self) -> Dict:
        """返回 Agent 能力描述"""
        return {
            "agent_id": self.name,
            "name": self.name,
            "role": self.role,
            "capabilities": self.capabilities
        }
```

#### 2. 消息传递

```python
class Message:
    def __init__(
        self,
        sender: str,
        receiver: str,
        content: str,
        message_type: str = "request",
        metadata: Dict = None
    ):
        self.sender = sender
        self.receiver = receiver
        self.content = content
        self.type = message_type
        self.metadata = metadata or {}
        self.timestamp = datetime.now()

class MessageBus:
    def __init__(self):
        self.agents = {}
        self.message_queue = asyncio.Queue()

    def register_agent(self, agent: Agent):
        """注册 Agent"""
        self.agents[agent.name] = agent

    async def send(self, message: Message):
        """发送消息"""
        await self.message_queue.put(message)

    async def start(self):
        """启动消息总线"""
        while True:
            message = await self.message_queue.get()
            receiver = self.agents.get(message.receiver)
            if receiver:
                response = await receiver.process(message)
                if response:
                    await self.send(response)
```

#### 3. 任务编排

```python
class TaskOrchestrator:
    def __init__(self, agents: List[Agent]):
        self.agents = agents
        self.task_graph = {}

    def define_workflow(self, workflow: Dict):
        """定义工作流"""
        self.task_graph = workflow

    async def execute(self, task: str) -> Dict:
        """执行任务"""
        current_step = self.task_graph["start"]
        results = {}
        context = {"task": task}

        while current_step:
            agent = self.get_agent(current_step["agent"])
            result = await agent.process(
                Message(
                    sender="orchestrator",
                    receiver=agent.name,
                    content=current_step["prompt"],
                    metadata=context
                )
            )
            results[current_step["name"]] = result.content
            context.update(result.metadata)

            # 决定下一步
            current_step = self.next_step(current_step, result)

        return results

    def next_step(self, current_step, result):
        """根据结果决定下一步"""
        if "next" in current_step:
            return current_step["next"]
        return None
```

#### 4. A2A 通信实现

```python
import aiohttp
from typing import Optional

class A2AClient:
    def __init__(self, base_url: str, auth_token: str):
        self.base_url = base_url
        self.auth_token = auth_token
        self.session = None

    async def __aenter__(self):
        self.session = aiohttp.ClientSession(
            headers={"Authorization": f"Bearer {self.auth_token}"}
        )
        return self

    async def __aexit__(self, exc_type, exc_val, exc_tb):
        if self.session:
            await self.session.close()

    async def discover_agents(self) -> List[Dict]:
        """发现可用的 Agent"""
        async with self.session.get(
            f"{self.base_url}/agents"
        ) as response:
            return await response.json()

    async def send_task(
        self,
        agent_id: str,
        task: Dict,
        timeout: int = 300
    ) -> Dict:
        """向远程 Agent 发送任务"""
        payload = {
            "task": task,
            "callback_url": f"{self.base_url}/callbacks"
        }

        async with self.session.post(
            f"{self.base_url}/agents/{agent_id}/tasks",
            json=payload,
            timeout=aiohttp.ClientTimeout(total=timeout)
        ) as response:
            return await response.json()

    async def get_task_status(self, task_id: str) -> Dict:
        """获取任务状态"""
        async with self.session.get(
            f"{self.base_url}/tasks/{task_id}"
        ) as response:
            return await response.json()

class A2AServer:
    def __init__(self, agent: Agent):
        self.agent = agent
        self.app = aiohttp.web.Application()
        self._setup_routes()

    def _setup_routes(self):
        """设置路由"""
        self.app.router.add_get('/agent-card', self.get_agent_card)
        self.app.router.add_post('/tasks', self.create_task)
        self.app.router.add_get('/tasks/{task_id}', self.get_task)

    async def get_agent_card(self, request):
        """返回 Agent Card"""
        return aiohttp.web.json_response(self.agent.get_agent_card())

    async def create_task(self, request):
        """创建新任务"""
        data = await request.json()
        task_id = f"task_{uuid.uuid4()}"

        # 异步处理任务
        asyncio.create_task(self._process_task(task_id, data))

        return aiohttp.web.json_response({
            "task_id": task_id,
            "status": "accepted"
        })

    async def _process_task(self, task_id: str, task_data: Dict):
        """处理任务"""
        message = Message(
            sender="external",
            receiver=self.agent.name,
            content=task_data["task"]["description"]
        )
        result = await self.agent.process(message)
        # 存储结果，通知回调...

    async def get_task(self, request):
        """获取任务状态和结果"""
        task_id = request.match_info['task_id']
        # 从存储中获取任务状态...
        return aiohttp.web.json_response({
            "task_id": task_id,
            "status": "completed",
            "result": "..."
        })
```

---

## 落地方案

### 1. 企业级 Multi-Agent 架构

```
┌─────────────────────────────────────────────────────────────┐
│                      前端层 / API 层                         │
│  (Agentspace, 企业门户, 移动应用)                            │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐      │
│  │  用户 Agent  │  │  管理 Agent  │  │  分析 Agent  │      │
│  └──────────────┘  └──────────────┘  └──────────────┘      │
│          ↓                  ↓                  ↓             │
│  ┌──────────────────────────────────────────────────┐       │
│  │              A2A 消息总线                         │       │
│  │        (服务发现, 路由, 负载均衡)                 │       │
│  └──────────────────────────────────────────────────┘       │
│          ↓                  ↓                  ↓             │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐      │
│  │  HR Agent    │  │  IT Agent    │  │ 财务 Agent   │      │
│  └──────────────┘  └──────────────┘  └──────────────┘      │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                      服务层                                 │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐   │
│  │   LLM    │  │  向量库  │  │  工具    │  │  数据库  │   │
│  │  服务    │  │          │  │  服务    │  │          │   │
│  └──────────┘  └──────────┘  └──────────┘  └──────────┘   │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                      数据层                                 │
│  企业数据、知识库、文档、API                                 │
└─────────────────────────────────────────────────────────────┘
```

### 2. 分布式部署方案

#### Spring AI Alibaba + Nacos

```java
@SpringBootApplication
@EnableDiscoveryClient
@EnableCircuitBreaker
public class MultiAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(MultiAgentApplication.class, args);
    }

    @Bean
    public AgentRegistry agentRegistry(NacosDiscoveryProperties nacos) {
        return new NacosAgentRegistry(nacos);
    }

    @Bean
    public A2AMessageBus messageBus() {
        return new A2AMessageBus(
            MessageBusConfig.builder()
                .protocol("a2a")
                .port(8080)
                .authentication(new JwtAuth())
                .build()
        );
    }
}

@Service
public class HRServiceAgent {

    @Autowired
    private AgentRegistry registry;

    @Autowired
    private A2AMessageBus messageBus;

    @PostConstruct
    public void register() {
        AgentDefinition definition = AgentDefinition.builder()
            .agentId("hr-screening")
            .name("HR Screening Agent")
            .capabilities(List.of("resume_analysis", "interview_scheduling"))
            .endpoint("/a2a/agent")
            .build();

        registry.register(definition);
    }

    @A2AEndpoint
    public async TaskResult handleTask(TaskRequest request) {
        // 处理任务逻辑
    }
}
```

### 3. 真实落地案例

#### 案例 1：候选人招聘流程

**场景**：从职位发布到候选人入职的全流程自动化

**Agent 分工**：
- **HR Agent**：职位需求分析、简历筛选
- **Scheduling Agent**：面试时间安排
- **Background Check Agent**：背景调查
- **Onboarding Agent**：入职流程处理

**A2A 协作流程**：
```
用户: "招聘 5 年经验的后端工程师"
    ↓
HR Agent ──A2A──→ Resume Agent (获取简历)
    ↓
HR Agent ──A2A──→ Scheduling Agent (安排面试)
    ↓
HR Agent ──A2A──→ Background Agent (背景调查)
    ↓
HR Agent ──A2A──→ Onboarding Agent (准备入职)
    ↓
结果: 完整的招聘报告和入职准备
```

#### 案例 2：智能运维系统

**场景**：从问题检测到自动修复的全流程

**Agent 分工**：
- **Monitor Agent**：监控和告警
- **Diagnosis Agent**：问题诊断
- **Fix Agent**：自动修复
- **Report Agent**：生成报告

#### 案例 3：供应链优化

**Agent 分工**：
- **Demand Agent**：需求预测
- **Inventory Agent**：库存管理
- **Supplier Agent**：供应商协调
- **Logistics Agent**：物流优化

---

## 最佳实践

### 设计原则

1. **单一职责**：每个 Agent 专注一个领域
2. **松耦合**：通过 A2A 协议解耦依赖
3. **可观测性**：完整记录通信和任务状态
4. **安全优先**：认证授权，数据加密
5. **优雅降级**：Agent 故障时的处理策略

### 性能优化

```python
# 1. Agent 池化管理
class AgentPool:
    def __init__(self, agent_class, pool_size=5):
        self.pool = asyncio.Semaphore(pool_size)
        self.agents = [agent_class() for _ in range(pool_size)]

    async def acquire(self):
        await self.pool.acquire()
        return self.agents.pop()

    def release(self, agent):
        self.agents.append(agent)
        self.pool.release()

# 2. 任务批处理
class BatchTaskProcessor:
    async def process_batch(self, tasks: List[Task], batch_size=10):
        results = []
        for i in range(0, len(tasks), batch_size):
            batch = tasks[i:i+batch_size]
            batch_results = await asyncio.gather(
                *[self.process_single(t) for t in batch]
            )
            results.extend(batch_results)
        return results

# 3. 缓存 Agent 能力信息
class AgentRegistry:
    def __init__(self):
        self.cache = TTLCache(maxsize=1000, ttl=3600)

    async def get_agent_capabilities(self, agent_id: str):
        if agent_id in self.cache:
            return self.cache[agent_id]

        capabilities = await self._fetch_capabilities(agent_id)
        self.cache[agent_id] = capabilities
        return capabilities
```

### 安全建议

```python
class SecureA2AClient(A2AClient):
    async def send_task(self, agent_id: str, task: Dict):
        # 1. 任务内容验证
        self._validate_task(task)

        # 2. 敏感数据脱敏
        sanitized = self._sanitize(task)

        # 3. 添加审计日志
        await self._audit_log("send_task", agent_id, sanitized)

        # 4. 发送
        return await super().send_task(agent_id, sanitized)

    def _validate_task(self, task: Dict):
        # 验证任务格式和内容
        if "description" not in task:
            raise ValueError("Missing task description")

    def _sanitize(self, task: Dict) -> Dict:
        # 移除敏感信息
        sensitive_keys = ["password", "token", "secret"]
        sanitized = task.copy()
        for key in sensitive_keys:
            sanitized.pop(key, None)
        return sanitized
```

---

## 参考资料

### A2A 协议

1. **Google 官方公告**: [Announcing the Agent2Agent Protocol (A2A)](https://developers.googleblog.com/en/a2a-a-new-era-of-agent-interoperability/)
2. **IBM 文档**: [What is A2A protocol (Agent2Agent)?](https://www.ibm.com/think/topics/agent2agent-protocol)
3. **WWT 深度解析**: [Agent-2-Agent Protocol (A2A) - A Deep Dive](https://www.wwt.com/blog/agent-2-agent-protocol-a2a-a-deep-dive)
4. **Elastic 实践**: [A2A Protocol & MCP: Creating an LLM Agent newsroom](https://www.elastic.co/search-labs/blog/a2a-protocol-mcp-llm-agent-workflow-elasticsearch)

### Multi-Agent 框架

5. **LangGraph 多 Agent 工作流**: [LangGraph: Multi-Agent Workflows](https://blog.langchain.com/langgraph-multi-agent-workflows/)
6. **CrewAI 官网**: [https://www.crewai.com/](https://www.crewai.com/)
7. **Microsoft AutoGen**: [https://microsoft.github.io/autogen/](https://microsoft.github.io/autogen/)
8. **OpenAI Swarm**: [https://github.com/openai/swarm](https://github.com/openai/swarm)

### 框架对比

9. **LangChain vs CrewAI vs AutoGen**: [Medium](https://medium.com/@data.ai.oliver/langchain-vs-crewai-vs-autogen-a-practical-guide-to-choosing-an-ai-agent-framework-a2d5de59b6c4)
10. **LangGraph vs CrewAI vs OpenAI Swarm**: [nuvi.dev](https://nuvi.dev/blog/ai-agent-framework-comparison-langgraph-crewai-openai-swarm)

### 中文资源

11. **2024年大模型 Multi-agent 多智能体应用技术**: [知乎](https://zhuanlan.zhihu.com/p/671355141)
12. **2025年AI智能体元年深度解析**: [CSDN](https://blog.csdn.net/zuiyuelong/article/details/149132565)
13. **从技术实验到产业落地多智能体**: [阿里云](https://developer.aliyun.com/article/1707545)
14. **大模型 Agent 编排全解析**: [BetterYeah](https://www.betteryeah.com/blog/llm-agent-orchestration-multi-agent-collaboration-best-practices)

### 架构与实践

15. **Orchestrating Multi-Agent Workflows with MCP & A2A**: [Iguazio](https://www.iguazio.com/blog/orchestrating-multi-agent-workflows-with-mcp-a2a/)
16. **AgentMaster: A Multi-Agent Conversational Framework**: [arXiv](https://arxiv.org/html/2507.21105v1)
17. **When to Choose Single Agent + MCP or Multi Agent + A2A**: [CData](https://www.cdata.com/blog/choosing-single-agent-with-mcp-vs-multi-agent-with-a2a)

---

## 总结

### 关键要点

1. **A2A 是 Multi-Agent 互操作的关键**：2025年4月由 Google 发布，50+ 企业支持
2. **A2A 与 MCP 互补**：A2A 负责 Agent 间通信，MCP 负责工具访问
3. **主流框架各有优势**：AutoGen 成熟、CrewAI 直观、LangGraph 可视化
4. **落地方案需考虑架构**：层次化、平等协作、混合架构各有适用场景
5. **安全和可观测性至关重要**：企业级部署必须重视

### 发展趋势

- **2024年**：Multi-Agent 应用元年
- **2025年**：A2A 标准化，企业级落地
- **2026年**：企业智能体上岗元年

### 选型建议

| 场景 | 推荐方案 |
|------|---------|
| 快速原型 | OpenAI Swarm |
| 复杂工作流 | LangGraph |
| 角色协作 | CrewAI |
| 对话系统 | AutoGen |
| 企业级 | Spring AI + A2A |
| 分布式 | Nacos + A2A |

---

*最后更新：2026年1月*
