"""Utility functions for creating embedding services from settings."""

from typing import Optional
from loguru import logger

from ..config.settings import settings
from .factory import create_embedding_service, EmbeddingProvider
from .base import EmbeddingService


def create_embedding_from_settings() -> EmbeddingService:
    """
    Create embedding service from application settings.
    
    Returns:
        Configured embedding service based on settings
    """
    provider_map = {
        "local": EmbeddingProvider.LOCAL,
        "siliconflow": EmbeddingProvider.SILICONFLOW,
        "volcengine": EmbeddingProvider.VOLCENGINE,
    }
    
    provider = provider_map.get(settings.embedding_provider, EmbeddingProvider.LOCAL)
    
    # Get provider-specific credentials
    api_key = _get_api_key_for_provider(provider)
    base_url = _get_base_url_for_provider(provider)
    
    # Get extra parameters
    extra_params = {}
    if provider == EmbeddingProvider.LOCAL:
        extra_params["device"] = settings.embedding_device
    
    service = create_embedding_service(
        provider=provider,
        model_name=settings.embedding_model,
        api_key=api_key,
        base_url=base_url,
        dimension=settings.embedding_dimension,
        **extra_params
    )
    
    logger.info(f"Created {provider.value} embedding service with model: {settings.embedding_model}")
    return service


def _get_api_key_for_provider(provider: EmbeddingProvider) -> Optional[str]:
    """Get API key for specific provider from settings."""
    key_map = {
        EmbeddingProvider.SILICONFLOW: settings.siliconflow_api_key,
        EmbeddingProvider.VOLCENGINE: settings.volcengine_api_key,
        EmbeddingProvider.LOCAL: None,
    }
    return key_map.get(provider)


def _get_base_url_for_provider(provider: EmbeddingProvider) -> Optional[str]:
    """Get base URL for specific provider from settings."""
    url_map = {
        EmbeddingProvider.SILICONFLOW: settings.siliconflow_base_url,
        EmbeddingProvider.VOLCENGINE: settings.volcengine_base_url,
        EmbeddingProvider.LOCAL: None,
    }
    return url_map.get(provider)