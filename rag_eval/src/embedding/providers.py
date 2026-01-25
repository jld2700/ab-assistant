"""Cloud provider embedding service implementations."""

import httpx
from typing import List, Dict, Any
from enum import Enum
from loguru import logger

from .base import EmbeddingService, EmbeddingConfig


class EmbeddingProvider(Enum):
    """Supported embedding providers."""
    SILICONFLOW = "siliconflow"
    VOLCENGINE = "volcengine"
    LOCAL = "local"


class VolcengineEmbeddingService(EmbeddingService):
    """字节火山引擎 embedding service."""
    
    DEFAULT_DIMENSION = 1024
    API_URL = "https://ark.cn-beijing.volces.com/api/v3/embeddings"
    
    @property
    def provider_name(self) -> str:
        return "volcengine"
        
    def encode(self, texts: List[str]) -> List[List[float]]:
        """Encode texts using 火山引擎 API."""
        valid_texts = [text for text in texts if text and text.strip()]
        if not valid_texts:
            return []
            
        headers = {
            "Authorization": f"Bearer {self.config.api_key}",
            "Content-Type": "application/json"
        }
        
        payload = {
            "model": self.config.model_name,
            "input": valid_texts
        }
        
        try:
            with httpx.Client(timeout=60.0) as client:
                response = client.post(self.API_URL, json=payload, headers=headers)
                response.raise_for_status()
                result = response.json()
                
            embeddings = [item["embedding"] for item in result["data"]]
            self._dimension = len(embeddings[0]) if embeddings else self._dimension
            
            result_embeddings = []
            valid_idx = 0
            for text in texts:
                if text and text.strip():
                    result_embeddings.append(embeddings[valid_idx])
                    valid_idx += 1
                else:
                    result_embeddings.append([0.0] * (self._dimension or self.DEFAULT_DIMENSION))
                    
            return result_embeddings
            
        except Exception as e:
            logger.error(f"火山引擎 API error: {e}")
            raise
            
    def encode_single(self, text: str) -> List[float]:
        """Encode a single text."""
        result = self.encode([text])
        return result[0] if result else []


class SiliconFlowEmbeddingService(EmbeddingService):
    """SiliconFlow embedding service (updated from existing implementation)."""
    
    DEFAULT_DIMENSION = 1024
    API_URL = "https://api.siliconflow.cn/v1/embeddings"
    
    @property
    def provider_name(self) -> str:
        return "siliconflow"
        
    def encode(self, texts: List[str]) -> List[List[float]]:
        """Encode texts using SiliconFlow API with batching."""
        # Handle nested lists and validate input
        flat_texts = []
        for item in texts:
            if isinstance(item, list):
                flat_texts.extend(item)
            elif isinstance(item, str):
                flat_texts.append(item)
            else:
                flat_texts.append(str(item))
                
        valid_texts = [text for text in flat_texts if text and text.strip()]
        if not valid_texts:
            return []
            
        # Process in batches to avoid HTTP 413 errors
        batch_size = 32  # Conservative batch size for API limits
        all_embeddings = []
        
        for i in range(0, len(valid_texts), batch_size):
            batch = valid_texts[i:i + batch_size]
            
            headers = {
                "Authorization": f"Bearer {self.config.api_key}",
                "Content-Type": "application/json"
            }
            
            payload = {
                "model": self.config.model_name,
                "input": batch,
                "encoding_format": "float"
            }
            
            with httpx.Client(timeout=60.0) as client:
                response = client.post(self.API_URL, json=payload, headers=headers)
                response.raise_for_status()
                result = response.json()
                
            batch_embeddings = [item["embedding"] for item in result["data"]]
            all_embeddings.extend(batch_embeddings)
            
            logger.info(f"Processed embedding batch {i//batch_size + 1}: {len(batch)} texts")
                    
        # Map back to original input order
        result_embeddings = []
        valid_idx = 0
        for text in flat_texts:
            if text and text.strip():
                if valid_idx < len(all_embeddings):
                    result_embeddings.append(all_embeddings[valid_idx])
                    valid_idx += 1
                else:
                    result_embeddings.append([0.0] * (self._dimension or self.DEFAULT_DIMENSION))
                    
        # Auto-detect dimension from first valid embedding
        if result_embeddings:
            first_valid_embedding = next((emb for emb in result_embeddings if any(x != 0.0 for x in emb)), None)
            if first_valid_embedding:
                actual_dim = len(first_valid_embedding)
                if actual_dim != self._dimension:
                    logger.info(f"Auto-detected embedding dimension: {actual_dim}")
                    self._dimension = actual_dim
                    
        return result_embeddings
            
    def encode_single(self, text: str) -> List[float]:
        """Encode a single text."""
        result = self.encode([text])
        return result[0] if result else []


class LocalEmbeddingService(EmbeddingService):
    """Local embedding service using sentence-transformers."""
    
    @property
    def provider_name(self) -> str:
        return "local"
        
    def __init__(self, config: EmbeddingConfig):
        super().__init__(config)
        from sentence_transformers import SentenceTransformer
        
        logger.info(f"Loading local embedding model: {self.config.model_name}")
        self.model = SentenceTransformer(
            self.config.model_name, 
            device=self.config.extra_params.get("device", "cpu")
        )
        self._dimension = self.model.get_sentence_embedding_dimension()
        logger.info(f"Local model loaded. Dimension: {self._dimension}")
        
    def encode(self, texts: List[str]) -> List[List[float]]:
        """Encode texts using local model."""
        valid_texts = [text for text in texts if text and text.strip()]
        if not valid_texts:
            return [[0.0] * self._dimension for _ in texts]
            
        embeddings = self.model.encode(valid_texts, convert_to_numpy=True).tolist()
        
        result_embeddings = []
        valid_idx = 0
        for text in texts:
            if text and text.strip():
                result_embeddings.append(embeddings[valid_idx])
                valid_idx += 1
            else:
                result_embeddings.append([0.0] * self._dimension)
                
        return result_embeddings
        
    def encode_single(self, text: str) -> List[float]:
        """Encode a single text."""
        if not text or not text.strip():
            return [0.0] * self._dimension
        return self.model.encode([text], convert_to_numpy=True).tolist()[0]