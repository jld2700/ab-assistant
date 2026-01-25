# Rerank 模型调研报告

## 目录
- [概述](#概述)
- [开源模型](#开源模型)
- [闭源/商业 API 模型](#闭源商业-api-模型)
- [模型对比](#模型对比)
- [技术趋势](#技术趋势)
- [选型建议](#选型建议)
- [参考资料](#参考资料)

---

## 概述

Rerank 模型是 RAG (Retrieval-Augmented Generation) 系统中的关键组件，用于对检索到的文档进行重新排序，提升最终答案的准确性。2024 年成为 reranker 模型的爆发之年，多家厂商推出了新一代产品。

### Rerank 在 RAG 系统中的作用

```
用户查询
    ↓
Embedding 检索 → 获取 Top-K 文档（粗排）
    ↓
Rerank 重排 → 获取 Top-N 文档（精排，N << K）
    ↓
LLM 生成 → 最终答案
```

---

## 开源模型

### BAAI BGE 系列

| 模型 | 发布时间 | 参数量 | 语言支持 | 上下文长度 | 特点 |
|------|---------|--------|---------|-----------|------|
| **bge-reranker-base** | 2023年9月 | 278M | 中英双语 | 512 | 最早的 BGE reranker |
| **bge-reranker-large** | 2023年9月 | 560M | 中英双语 | 512 | 更高精度版本 |
| **bge-reranker-v2-m3** | 2024年2月5日 | 轻量级 | 多语言 | - | 多语言轻量版本 |
| **bge-reranker-v2-gemma** | 2024年3月18日 | - | 多语言 | - | 基于 Gemma 架构 |
| **bge-reranker-v2.5-gemma2** | 2024年7月26日 | - | 多语言 | - | 基于 gemma-2-9b |

**BGE Reranker v3 状态**：
- ❗ **尚未正式发布**
- 仅在 2025年1月的学术论文中被提及
- 无官方 HuggingFace 模型页面
- 当前最新公开版本为 v2.5

**GitHub**: [FlagOpen/FlagEmbedding](https://github.com/FlagOpen/FlagEmbedding)

---

### Jina AI 系列

| 模型 | 发布时间 | 参数量 | 语言支持 | 上下文长度 | 特点 |
|------|---------|--------|---------|-----------|------|
| **jina-reranker-v2-base-multilingual** | 2024年6月20日 | - | 100+ 语言 | 1024 tokens | 多语言，推理速度提升 6 倍 |
| **jina-reranker-m0** | 2024年 | - | 多语言多模态 | - | 支持文档检索 |

**核心特性**：
- Cross-encoder 架构
- 专门设计用于 Agentic RAG
- 支持代码搜索和检索
- 处理长文本能力

**官网**: [jina.ai/models](https://jina.ai/models/jina-reranker-v2-base-multilingual/)
**HuggingFace**: [jinaai/jina-reranker-v2-base-multilingual](https://huggingface.co/jinaai/jina-reranker-v2-base-multilingual)

---

### Mixedbread AI 系列

| 模型 | 发布时间 | 参数量 | 语言支持 | 上下文长度 | 许可证 | 特点 |
|------|---------|--------|---------|-----------|--------|------|
| **mxbai-rerank-base-v2** | 2024年 | 0.5B | 100+ 语言 | 8K | Apache 2.0 | 基础版本 |
| **mxbai-rerank-large-v2** | 2024年 | 1.5B | 100+ 语言 | 8K | Apache 2.0 | 高精度版本 |
| **mxbai-rerank-xsmall-v1** | 2024年 | - | 多语言 | - | Apache 2.0 | 超轻量版本 |

**核心特性**：
- **Apache 2.0 许可证** - 完全开源，可商用
- 基于 Qwen-2.5 架构
- **State-of-the-art 准确性** - 在基准测试中超越包括 Cohere 和 Voyage 在内的领先开源和闭源 reranker
- 专为 RAG 应用设计，有效减少"信息噪音"

**HuggingFace**: [mixedbread-ai](https://huggingface.co/mixedbread-ai)
**GitHub**: [mixedbread-ai/mxbai-rerank](https://github.com/mixedbread-ai/mxbai-rerank)

---

## 闭源/商业 API 模型

### Cohere 系列

| 模型 | 发布时间 | 上下文窗口 | 状态 | 特点 |
|------|---------|-----------|------|------|
| **Rerank 2.0** | 2023年 | - | ❌ 2024年3月31日停用 | 早期版本 |
| **Rerank 3** | 2024年上半年 | - | ✅ 可用 | 企业级搜索 |
| **Rerank 3.5** | 2024年12月2日 | 标准窗口 | ✅ 可用 | 改进推理和多语言能力 |
| **Rerank 4** | 2024年7月24日 | 3.5 的 4 倍 | ✅ 可用 | 最强大的 reranker |

**核心特性**：
- Rerank 4 被描述为"Cohere 最强大的 reranker"
- Rerank 3.5 已在 Amazon Bedrock 上可用（2024年12月1日）
- Rerank 3.5 预计于 2025年5月14日停用（首个替代模型发布后至少 6 个月）

**官网**: [cohere.com/rerank](https://cohere.com/rerank)
**文档**: [Cohere Models](https://docs.cohere.com/docs/models)

---

### Voyage AI 系列

| 模型 | 发布时间 | 上下文长度 | 特点 |
|------|---------|-----------|------|
| **rerank-2** | 2024年9月30日 | 16K (查询+文档)，4K (纯查询) | 通用型，多语言支持 |
| **rerank-2-lite** | 2024年9月30日 | - | 轻量版本，灵活的按 token 计费 |
| **rerank-2.5** | 2025年 | - | 更强性能版本 |

**核心特性**：
- 专为质量优化的通用 reranker
- 灵活的、基于 token 的定价
- 支持企业级应用

**官网**: [Voyage AI](https://blog.voyageai.com/2024/09/30/rerank-2/)
**AWS Marketplace**: [rerank-2](https://aws.amazon.com/marketplace/pp/prodview-bvphyve3jcbtu)

---

## 模型对比

### 性能对比

| 维度 | BGE v2.5 | Jina v2 | mxbai v2 | Cohere R4 | Voyage-2 |
|------|----------|---------|---------|-----------|----------|
| 开源程度 | ✅ 开源 | ✅ 开源 | ✅ Apache 2.0 | ❌ 闭源 | ❌ 闭源 |
| 部署方式 | 本地/云端 | 本地/云端 | 本地/云端 | API only | API only |
| 多语言支持 | ✅ | ✅ 100+ | ✅ 100+ | ✅ | ✅ |
| 上下文长度 | 中等 | 1024 | 8K | 超长 | 16K |
| 商业使用 | ✅ | ✅ | ✅ 完全自由 | 需付费 | 需付费 |
| 基准性能 | 优秀 | 优秀 | **SOTA** | 卓越 | 卓越 |

### Token 成本对比

| 模型类型 | 初期成本 | 长期成本 | 灵活性 |
|---------|---------|---------|--------|
| **开源本地部署** | 高（服务器） | 低 | 高 |
| **开源 API 服务** | 中 | 中 | 中 |
| **闭源 API** | 低 | 高 | 低 |

---

## 技术趋势

### 2023-2024 发展历程

```
2023年9月
├── BGE 首批 reranker 发布 (base/large)
└── 开源 reranker 时代开启

2024年上半年
├── BGE v2-m3 发布（2月）
├── BGE v2-gemma 发布（3月）
└── Jina v2 发布（6月）

2024年下半年
├── BGE v2.5-gemma2 发布（7月）
├── Cohere Rerank 4 发布（7月）
├── mixedbread mxbai-v2 发布
├── Voyage rerank-2 发布（9月）
└── Cohere Rerank 3.5 发布（12月）

2025年
├── BGE v3（论文提及，未正式发布）
└── Jina v3（研发中）
```

### 关键趋势

1. **多语言成为标配**：主流模型都支持 100+ 语言
2. **上下文长度大幅提升**：从 512 tokens 提升到 8K-16K
3. **开源模型竞争力增强**：mxbai-v2 在基准测试中超越闭源模型
4. **许可证宽松化**：Apache 2.0 等宽松许可促进采用
5. **专用化方向**：代码搜索、多模态等专用 reranker 出现

---

## 选型建议

### 选择开源模型的场景

| 场景 | 推荐模型 | 理由 |
|------|---------|------|
| **完全自主可控** | mxbai-rerank-large-v2 | Apache 2.0 许可，可商用 |
| **中英双语优化** | bge-reranker-large | 专门针对中英优化 |
| **多语言需求** | jina-reranker-v2-base | 100+ 语言，推理快 |
| **资源受限** | mxbai-rerank-base-v2 | 0.5B 参数，轻量 |
| **长文档处理** | mxbai-rerank-large-v2 | 8K 上下文 |

### 选择闭源 API 的场景

| 场景 | 推荐模型 | 理由 |
|------|---------|------|
| **最高性能要求** | Cohere Rerank 4 | 业界最强性能 |
| **超长上下文** | Voyage rerank-2 | 16K 上下文 |
| **快速集成** | Cohere Rerank 3.5 | API 即用，稳定 |
| **企业级支持** | Cohere/Voyage | SLA 保障 |

### 决策流程图

```
需要部署 Reranker？
    │
    ├─ 是否有数据隐私要求？
    │   ├─ 是 → 开源本地部署
    │   └─ 否 → 继续判断
    │
    ├─ 预算是否充足？
    │   ├─ 是 → 闭源 API（Cohere R4）
    │   └─ 否 → 继续判断
    │
    ├─ 是否需要商用？
    │   ├─ 是 → mxbai (Apache 2.0)
    │   └─ 否 → 任意开源模型
    │
    └─ 语言需求？
        ├─ 中英 → bge-reranker-large
        ├─ 多语言 → jina v2 / mxbai v2
        └─ 特定语言 → 选择对应优化模型
```

---

## 参考资料

### 综合指南

1. **Ultimate Guide to Choosing the Best Reranking Model in 2025** - [zeroentropy.dev](https://www.zeroentropy.dev/articles/ultimate-guide-to-choosing-the-best-reranking-model-in-2025)
2. **主流开源Rerank 模型解析与选型指南（2026 版）** - [掘金](https://juejin.cn/post/7592531796040007714)
3. **2025年最佳RAG重排序模型盘点** - [CSDN](https://blog.csdn.net/xuebinding/article/details/151579282)
4. **Mastering RAG: How to Select A Reranking Model** - [Galileo AI](https://galileo.ai/blog/mastering-rag-how-to-select-a-reranking-model)

### 开源模型

5. **FlagOpen/FlagEmbedding** - [GitHub](https://github.com/FlagOpen/FlagEmbedding)
6. **BAAI/bge-reranker-v2-m3** - [HuggingFace](https://huggingface.co/BAAI/bge-reranker-v2-m3)
7. **BAAI/bge-reranker-large** - [HuggingFace](https://huggingface.co/BAAI/bge-reranker-large)
8. **jinaai/jina-reranker-v2-base-multilingual** - [HuggingFace](https://huggingface.co/jinaai/jina-reranker-v2-base-multilingual)
9. **mixedbread-ai/mxbai-rerank-large-v2** - [HuggingFace](https://huggingface.co/mixedbread-ai/mxbai-rerank-large-v2)
10. **AnswerDotAI/rerankers** - [GitHub](https://github.com/AnswerDotAI/rerankers)

### 闭源模型

11. **Cohere Rerank** - [官网](https://cohere.com/rerank)
12. **Cohere Rerank 3.5 发布** - [博客](https://cohere.com/blog/rerank-3pt5)
13. **Cohere Models 文档** - [docs.cohere.com](https://docs.cohere.com/docs/models)
14. **Voyage AI rerank-2** - [博客](https://blog.voyageai.com/2024/09/30/rerank-2/)
15. **Voyage rerank-2 AWS Marketplace** - [AWS](https://aws.amazon.com/marketplace/pp/prodview-bvphyve3jcbtu)

### 技术文档

16. **Jina Reranker API** - [jina.ai/reranker](https://jina.ai/reranker/)
17. **mixedbread Reranking Models** - [mixedbread.com](https://www.mixedbread.com/docs/models/reranking)
18. **Jina Reranker v2 CSDN 文章** - [CSDN](https://blog.csdn.net/Jina_AI/article/details/140115576)
19. **BGE Reranker 文档** - [bge-model.com](https://bge-model.com/tutorial/5_Reranking/5.2.html)

### 基准测试

20. **MTEB Leaderboard** - [HuggingFace Spaces](https://huggingface.co/spaces/mteb/leaderboard)
21. **LlamaIndex: Boosting RAG** - [博客](https://www.llamaindex.ai/blog/boosting-rag-picking-the-best-embedding-reranker-models-42d079022e83)

---

## 总结

**2024年是 Rerank 模型的转折之年**：

- **开源闭源差距缩小**：mxbai-v2 等开源模型在基准测试中达到甚至超越闭源模型
- **多语言能力普及**：100+ 语言支持成为标准配置
- **上下文大幅扩展**：从 512 tokens 普及到 8K-16K
- **许可证更宽松**：Apache 2.0 等许可促进商业应用
- **专用化趋势明显**：代码搜索、多模态等专用场景出现

**选型核心原则**：
- 数据敏感 → 开源本地部署
- 追求极致性能 → 闭源 API（Cohere R4）
- 成本敏感 → 开源模型（mxbai/bge）
- 多语言需求 → jina v2 / mxbai v2
- 长文档处理 → Voyage rerank-2 / mxbai v2

---

*最后更新：2026年1月*
