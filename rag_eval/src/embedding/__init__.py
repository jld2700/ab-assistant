"""Embedding service module."""

from .base import EmbeddingService, EmbeddingConfig
from .factory import create_embedding_service, EmbeddingProvider
from .providers import (
    VolcengineEmbeddingService,
    SiliconFlowEmbeddingService,
    LocalEmbeddingService
)

__all__ = [
    "EmbeddingService",
    "EmbeddingConfig", 
    "create_embedding_service",
    "EmbeddingProvider",
    "VolcengineEmbeddingService",
    "SiliconFlowEmbeddingService",
    "LocalEmbeddingService"
]