# Embedding Service Usage Examples

This document shows how to use the new embedding service abstraction.

## Basic Usage

### Using Settings Configuration

```python
from src.embedding.utils import create_embedding_from_settings

# Create embedding service based on configuration in settings.py
embedding_service = create_embedding_from_settings()

# Encode texts
texts = ["Hello world", "How are you?"]
embeddings = embedding_service.encode(texts)

# Encode single text
single_embedding = embedding_service.encode_single("Hello world")
```

### Creating Service Manually

```python
from src.embedding.factory import create_embedding_service, EmbeddingProvider

# SiliconFlow embedding service  
siliconflow_service = create_embedding_service(
    provider=EmbeddingProvider.SILICONFLOW,
    model_name="Qwen/Qwen3-Embedding-8B",
    api_key="your-siliconflow-api-key"
)

# 火山引擎 embedding service
volcengine_service = create_embedding_service(
    provider=EmbeddingProvider.VOLCENGINE,
    model_name="Doubao-pro-embedding-0001",
    api_key="your-volcengine-api-key"
)

# Local embedding service
local_service = create_embedding_service(
    provider=EmbeddingProvider.LOCAL,
    model_name="sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2",
    extra_params={"device": "cpu"}
)
```

## Configuration

### Environment Variables

Add to your `.env` file:

```env
# Embedding provider selection
EMBEDDING_PROVIDER=local  # or siliconflow, volcengine

# Local embedding
EMBEDDING_MODEL=sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2
EMBEDDING_DEVICE=cpu

# SiliconFlow
SILICONFLOW_API_KEY=your-siliconflow-key
SILICONFLOW_EMBEDDING_MODEL=Qwen/Qwen3-Embedding-8B

# 火山引擎
VOLCENGINE_API_KEY=your-volcengine-key
VOLCENGINE_EMBEDDING_MODEL=Doubao-pro-embedding-0001
```

## Supported Providers

| Provider | Description | Default Model |
|----------|-------------|---------------|
| `local` | Local sentence-transformers models | `paraphrase-multilingual-MiniLM-L12-v2` |
| `siliconflow` | SiliconFlow API | `Qwen/Qwen3-Embedding-8B` |
| `volcengine` | 字节火山引擎 API | `Doubao-pro-embedding-0001` |

## Backward Compatibility

The new abstraction maintains compatibility with existing code:

```python
# Old way (still works)
from src.vector_store.embeddings import SentenceTransformerEmbedding, SiliconFlowEmbedding

# New unified way (recommended)
from src.embedding.utils import create_embedding_from_settings

# Or using the unified wrapper
from src.vector_store.embeddings import UnifiedEmbeddingService
service = UnifiedEmbeddingService()
```

## Migration Guide

### From Existing SentenceTransformerEmbedding

```python
# Before
from src.vector_store.embeddings import SentenceTransformerEmbedding
service = SentenceTransformerEmbedding("model-name")

# After
from src.embedding.factory import create_embedding_service, EmbeddingProvider
service = create_embedding_service(
    provider=EmbeddingProvider.LOCAL,
    model_name="model-name"
)
```

### From Existing SiliconFlowEmbedding

```python
# Before
from src.vector_store.embeddings import SiliconFlowEmbedding
service = SiliconFlowEmbedding(
    model_name="Qwen/Qwen3-Embedding-8B",
    api_key="your-api-key"
)

# After
from src.embedding.factory import create_embedding_service, EmbeddingProvider
service = create_embedding_service(
    provider=EmbeddingProvider.SILICONFLOW,
    model_name="Qwen/Qwen3-Embedding-8B", 
    api_key="your-api-key"
)

### From 火山引擎 Services

```python
# Using new abstraction
from src.embedding.factory import create_embedding_service, EmbeddingProvider
service = create_embedding_service(
    provider=EmbeddingProvider.VOLCENGINE,
    model_name="Doubao-pro-embedding-0001",
    api_key="your-volcengine-api-key"
)
```