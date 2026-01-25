"""Factory for creating embedding services."""

from typing import Optional, Dict, Any
from loguru import logger

from .base import EmbeddingService, EmbeddingConfig
from .providers import (
    EmbeddingProvider,
    VolcengineEmbeddingService,
    SiliconFlowEmbeddingService,
    LocalEmbeddingService
)


def create_embedding_service(
    provider: EmbeddingProvider,
    model_name: Optional[str] = None,
    api_key: Optional[str] = None,
    base_url: Optional[str] = None,
    dimension: Optional[int] = None,
    **extra_params
) -> EmbeddingService:
    """
    Create an embedding service instance.
    
    Args:
        provider: The embedding provider
        model_name: Model name (if None, uses provider default)
        api_key: API key (if required)
        base_url: Base URL (if required)
        dimension: Embedding dimension (auto-detected if None)
        **extra_params: Additional provider-specific parameters
        
    Returns:
        Configured embedding service
    """
    
    config = EmbeddingConfig(
        model_name=model_name or _get_default_model(provider),
        api_key=api_key,
        base_url=base_url,
        dimension=dimension,
        extra_params=extra_params
    )
    
    service_map = {
        EmbeddingProvider.SILICONFLOW: SiliconFlowEmbeddingService,
        EmbeddingProvider.VOLCENGINE: VolcengineEmbeddingService,
        EmbeddingProvider.LOCAL: LocalEmbeddingService,
    }
    
    service_class = service_map.get(provider)
    if not service_class:
        raise ValueError(f"Unsupported embedding provider: {provider}")
        
    logger.info(f"Creating {provider.value} embedding service with model: {config.model_name}")
    return service_class(config)


def create_embedding_service_from_config(config_dict: Dict[str, Any]) -> EmbeddingService:
    """
    Create embedding service from configuration dictionary.
    
    Args:
        config_dict: Configuration dictionary with provider and settings
        
    Returns:
        Configured embedding service
    """
    provider_str = config_dict.get("provider", "local")
    try:
        provider = EmbeddingProvider(provider_str)
    except ValueError:
        raise ValueError(f"Unknown embedding provider: {provider_str}")
    
    return create_embedding_service(
        provider=provider,
        **{k: v for k, v in config_dict.items() if k != "provider"}
    )


def _get_default_model(provider: EmbeddingProvider) -> str:
    """Get default model for provider."""
    defaults = {
        EmbeddingProvider.SILICONFLOW: "BAAI/bge-m3",
        EmbeddingProvider.VOLCENGINE: "Doubao-pro-embedding-0001",
        EmbeddingProvider.LOCAL: "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2",
    }
    return defaults.get(provider, "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2")