"""Base embedding service abstraction."""

from abc import ABC, abstractmethod
from typing import List, Dict, Any, Optional
from pydantic import BaseModel


class EmbeddingConfig(BaseModel):
    """Configuration for embedding service."""
    
    model_name: str
    api_key: Optional[str] = None
    base_url: Optional[str] = None
    dimension: Optional[int] = None
    extra_params: Dict[str, Any] = {}
    

class EmbeddingService(ABC):
    """Abstract base class for embedding services."""
    
    def __init__(self, config: EmbeddingConfig):
        """
        Initialize embedding service.
        
        Args:
            config: Embedding configuration
        """
        self.config = config
        self._dimension = config.dimension
        
    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Return the name of the embedding provider."""
        pass
        
    @property
    def model_name(self) -> str:
        """Return the model name."""
        return self.config.model_name
        
    @property
    def dimension(self) -> Optional[int]:
        """Return the embedding dimension."""
        return self._dimension
        
    @abstractmethod
    def encode(self, texts: List[str]) -> List[List[float]]:
        """
        Encode texts to embeddings.
        
        Args:
            texts: List of texts to encode
            
        Returns:
            List of embedding vectors
        """
        pass
        
    @abstractmethod
    def encode_single(self, text: str) -> List[float]:
        """
        Encode a single text to embedding.
        
        Args:
            text: Text to encode
            
        Returns:
            Single embedding vector
        """
        pass
        
    def __call__(self, texts: List[str]) -> List[List[float]]:
        """Make the service callable."""
        return self.encode(texts)
        
    def embed_query(self, text: str, **kwargs) -> List[float]:
        """
        Embed a single query text (LangChain-compatible interface).
        
        Args:
            text: Query text to embed
            **kwargs: Additional keyword arguments
            
        Returns:
            Single embedding vector
        """
        return self.encode_single(text)
        
    def embed_documents(self, texts: List[str]) -> List[List[float]]:
        """
        Embed multiple document texts (LangChain-compatible interface).
        
        Args:
            texts: List of document texts to embed
            
        Returns:
            List of embedding vectors
        """
        return self.encode(texts)