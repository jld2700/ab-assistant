"""Tests for embedding module."""

import pytest
from unittest.mock import Mock, patch
from src.embedding.base import EmbeddingConfig
from src.embedding.factory import create_embedding_service, EmbeddingProvider
from src.embedding.providers import (
    VolcengineEmbeddingService,
    SiliconFlowEmbeddingService,
    LocalEmbeddingService
)


class TestEmbeddingConfig:
    """Test embedding configuration."""
    
    def test_embedding_config_creation(self):
        """Test creating embedding configuration."""
        config = EmbeddingConfig(
            model_name="test-model",
            api_key="test-key",
            dimension=512
        )
        
        assert config.model_name == "test-model"
        assert config.api_key == "test-key"
        assert config.dimension == 512


class TestEmbeddingFactory:
    """Test embedding service factory."""
    
    def test_create_siliconflow_service(self):
        """Test creating SiliconFlow embedding service."""
        service = create_embedding_service(
            provider=EmbeddingProvider.SILICONFLOW,
            model_name="Qwen/Qwen3-Embedding-8B",
            api_key="test-key"
        )
        
        assert isinstance(service, SiliconFlowEmbeddingService)
        assert service.provider_name == "siliconflow"
        assert service.model_name == "Qwen/Qwen3-Embedding-8B"
    
    def test_create_volcengine_service(self):
        """Test creating 火山引擎 embedding service."""
        service = create_embedding_service(
            provider=EmbeddingProvider.VOLCENGINE,
            model_name="Doubao-pro-embedding-0001",
            api_key="test-key"
        )
        
        assert isinstance(service, VolcengineEmbeddingService)
        assert service.provider_name == "volcengine"
        assert service.model_name == "Doubao-pro-embedding-0001"
    
    def test_unsupported_provider(self):
        """Test error for unsupported provider."""
        with pytest.raises(ValueError):
            create_embedding_service(
                provider="unsupported",
                model_name="test-model"
            )


class TestVolcengineEmbeddingService:
    """Test 火山引擎 embedding service."""
    
    @patch('httpx.Client')
    def test_encode_texts(self, mock_client):
        """Test encoding texts with 火山引擎."""
        mock_response = Mock()
        mock_response.raise_for_status.return_value = None
        mock_response.json.return_value = {
            "data": [
                {"embedding": [0.5, 0.6, 0.7, 0.8]}
            ]
        }
        
        mock_client.return_value.__enter__.return_value.post.return_value = mock_response
        
        config = EmbeddingConfig(
            model_name="Doubao-pro-embedding-0001",
            api_key="test-key"
        )
        service = VolcengineEmbeddingService(config)
        
        result = service.encode(["test text"])
        
        assert len(result) == 1
        assert result[0] == [0.5, 0.6, 0.7, 0.8]
        assert service.dimension == 4


class TestSiliconFlowEmbeddingService:
    """Test SiliconFlow embedding service."""
    
    @patch('httpx.Client')
    def test_encode_texts(self, mock_client):
        """Test encoding texts with SiliconFlow."""
        mock_response = Mock()
        mock_response.raise_for_status.return_value = None
        mock_response.json.return_value = {
            "data": [
                {"embedding": [0.7, 0.8, 0.9, 1.0]}
            ]
        }
        
        mock_client.return_value.__enter__.return_value.post.return_value = mock_response
        
        config = EmbeddingConfig(
            model_name="Qwen/Qwen3-Embedding-8B",
            api_key="test-key"
        )
        service = SiliconFlowEmbeddingService(config)
        
        result = service.encode(["test text"])
        
        assert len(result) == 1
        assert result[0] == [0.7, 0.8, 0.9, 1.0]
        assert service.dimension == 4


class TestLocalEmbeddingService:
    """Test local embedding service."""
    
    @patch('sentence_transformers.SentenceTransformer')
    def test_local_embedding_service(self, mock_transformer):
        """Test local embedding service."""
        mock_model = Mock()
        mock_model.get_sentence_embedding_dimension.return_value = 384
        mock_model.encode.return_value = [[0.1, 0.2, 0.3]]
        mock_transformer.return_value = mock_model
        
        config = EmbeddingConfig(
            model_name="test-model",
            extra_params={"device": "cpu"}
        )
        service = LocalEmbeddingService(config)
        
        assert service.provider_name == "local"
        assert service.dimension == 384
        
        result = service.encode(["test text"])
        assert result == [[0.1, 0.2, 0.3]]