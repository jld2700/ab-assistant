"""Embedding functions for vector stores."""

from typing import List
from loguru import logger
from sentence_transformers import SentenceTransformer
import httpx

from src.config.settings import settings
from src.embedding.utils import create_embedding_from_settings


class SentenceTransformerEmbedding:
    """SentenceTransformer embedding function for ChromaDB."""

    def __init__(self, model_name: str | None = None, device: str | None = None):
        """
        Initialize embedding function.

        Args:
            model_name: HuggingFace model name
            device: Device to run on (cpu, cuda, etc.)
        """
        self._model_name = model_name or settings.embedding_model
        self.device = device or settings.embedding_device

        logger.info(f"Loading embedding model: {self._model_name} on {self.device}")
        self.model = SentenceTransformer(self._model_name, device=self.device)
        logger.info(f"Embedding model loaded. Dimension: {self.model.get_sentence_embedding_dimension()}")

    def name(self) -> str:
        """Return the name of the embedding function."""
        return self._model_name

    def __call__(self, input: List[str]) -> List[List[float]]:
        """
        Encode texts to embeddings.

        Args:
            input: List of texts to encode

        Returns:
            List of embedding vectors
        """
        return self.model.encode(input, convert_to_numpy=True).tolist()


class SiliconFlowEmbedding:
    """SiliconFlow cloud-based embedding function."""

    SILICONFLOW_API_URL = "https://api.siliconflow.cn/v1/embeddings"
    DEFAULT_DIMENSION = 4096  # Qwen3-Embedding-8B dimension (updated from 1024)

    def __init__(
        self,
        model_name: str | None = None,
        api_key: str | None = None,
        dimension: int | None = None
    ):
        """
        Initialize SiliconFlow embedding function.

        Args:
            model_name: Model name (e.g., "Qwen/Qwen3-Embedding-8B")
            api_key: SiliconFlow API key
            dimension: Embedding dimension (will be auto-detected from API response if not provided)
        """
        self._model_name = model_name or settings.embedding_model
        self.api_key = api_key or settings.siliconflow_api_key
        self.dimension = dimension or self.DEFAULT_DIMENSION

        if not self.api_key:
            raise ValueError("SiliconFlow API key is required. Set SILICONFLOW_API_KEY in environment.")

        logger.info(f"Using SiliconFlow embedding model: {self._model_name}")

    def name(self) -> str:
        """Return the name of the embedding function."""
        return f"siliconflow_{self._model_name}"

    def __call__(self, input: List[str]) -> List[List[float]]:
        """
        Encode texts to embeddings via SiliconFlow API.

        Args:
            input: List of texts to encode

        Returns:
            List of embedding vectors
        """
        # Handle nested lists (flatten) and validate input
        flat_texts = []
        for item in input:
            if isinstance(item, list):
                # Flatten nested list
                flat_texts.extend(item)
            elif isinstance(item, str):
                flat_texts.append(item)
            else:
                # Convert to string
                flat_texts.append(str(item))

        if not flat_texts or not any(text and text.strip() for text in flat_texts):
            logger.error(f"Invalid input: {type(input)} = {input}")
            raise ValueError("Input must contain at least one non-empty string")

        # Filter out empty strings but preserve order
        valid_texts = [text for text in flat_texts if text and text.strip()]
        if not valid_texts:
            logger.error(f"No valid texts in input: {flat_texts}")
            raise ValueError("Input must contain at least one non-empty string")

        headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json"
        }

        payload = {
            "model": self._model_name,
            "input": valid_texts,
            "encoding_format": "float"
        }

        try:
            with httpx.Client(timeout=60.0) as client:
                response = client.post(self.SILICONFLOW_API_URL, json=payload, headers=headers)
                response.raise_for_status()
                result = response.json()

            embeddings = [item["embedding"] for item in result["data"]]

            validated_embeddings = []
            for i, embedding in enumerate(embeddings):
                if isinstance(embedding, (list, tuple)):
                    validated_embeddings.append(list(embedding))
                elif isinstance(embedding, (int, float)):
                    logger.error(f"API returned single float instead of embedding vector at index {i}: {embedding}")
                    validated_embeddings.append([float(embedding)])
                else:
                    try:
                        validated_embeddings.append(list(embedding))
                    except Exception as e:
                        logger.error(f"Failed to convert embedding at index {i} ({type(embedding)}) to list: {e}")
                        raise ValueError(f"Invalid embedding format at index {i}: {type(embedding)}")

            embeddings = validated_embeddings

            if embeddings and len(embeddings) > 0:
                first_embedding = embeddings[0]
                if isinstance(first_embedding, list):
                    actual_dim = len(first_embedding)
                    if actual_dim != self.dimension:
                        logger.info(f"Auto-detected embedding dimension: {actual_dim}, updating from {self.dimension}")
                        self.dimension = actual_dim
                else:
                    logger.error(f"First embedding is not a list: {type(first_embedding)}")
                    raise ValueError(f"Invalid embedding format: expected list, got {type(first_embedding)}")

            result_embeddings = []
            valid_idx = 0
            for text in flat_texts:
                if text and text.strip():
                    if valid_idx >= len(embeddings):
                        logger.error(f"Not enough embeddings for texts: need {len([t for t in flat_texts if t.strip()])}, have {len(embeddings)}")
                        raise ValueError("Embedding count mismatch")
                    result_embeddings.append(embeddings[valid_idx])
                    valid_idx += 1
                else:
                    result_embeddings.append([0.0] * self.dimension)

            return result_embeddings

        except httpx.HTTPStatusError as e:
            logger.error(f"SiliconFlow API error: {e.response.status_code} - {e.response.text}")
            logger.error(f"Request payload model: {payload['model']}, input count: {len(payload['input'])}")
            raise
        except Exception as e:
            logger.error(f"Error calling SiliconFlow API: {e}")
            raise

    def embed_query(self, text: str = None, **kwargs) -> List[float]:
        """
        Embed a single query text (LangChain-compatible interface).

        Args:
            text: Query text to embed
            **kwargs: Additional keyword arguments (for RAGAS compatibility),
                      supports 'input' as alternative to 'text'

        Returns:
            Single embedding vector
        """
        # RAGAS may pass 'input' instead of 'text'
        if text is None:
            text = kwargs.get('input')
        if text is None:
            raise ValueError("Either 'text' or 'input' must be provided")

        # Handle if text is already a list (unwrap it)
        if isinstance(text, list):
            if len(text) == 0:
                raise ValueError("Input list is empty")
            # Take first element if it's a list of lists
            if len(text) == 1 and isinstance(text[0], list):
                text = text[0]
            # Take first string if it's a list of strings
            elif isinstance(text[0], str):
                text = text[0]
            else:
                text = str(text[0])

        # Ensure text is a string
        if not isinstance(text, str):
            text = str(text)

        if not text.strip():
            raise ValueError("Query text cannot be empty")

        result = self.__call__([text])
        if not result or len(result) == 0:
            logger.error(f"Empty embedding result for text: {text[:50]}")
            raise ValueError("Failed to get embedding from API")

        embedding = result[0]
        if not isinstance(embedding, list):
            logger.error(f"Invalid embedding type: {type(embedding)}, expected list")
            raise ValueError(f"Invalid embedding type: {type(embedding)}, expected list of floats")

        # Update dimension if auto-detected
        if len(embedding) != self.dimension:
            self.dimension = len(embedding)

        return embedding

    def embed_documents(self, texts: List[str]) -> List[List[float]]:
        """
        Embed multiple document texts (LangChain-compatible interface).

        Args:
            texts: List of document texts to embed

        Returns:
            List of embedding vectors
        """
        return self.__call__(texts)


class UnifiedEmbeddingService:
    """Unified embedding service that uses new abstraction."""
    
    def __init__(self, provider_config=None):
        """
        Initialize unified embedding service.
        
        Args:
            provider_config: Optional provider configuration (uses settings if None)
        """
        if provider_config:
            from src.embedding.factory import create_embedding_service_from_config
            self.service = create_embedding_service_from_config(provider_config)
        else:
            self.service = create_embedding_from_settings()
    
    def name(self) -> str:
        """Return the name of the embedding function."""
        return f"{self.service.provider_name}_{self.service.model_name}"
    
    def __call__(self, input: List[str]) -> List[List[float]]:
        """Encode texts to embeddings."""
        return self.service.encode(input)
    
    def embed_query(self, text: str = None, **kwargs) -> List[float]:
        """Embed a single query text."""
        if text is None:
            text = kwargs.get('input')
        if text is None:
            raise ValueError("Either 'text' or 'input' must be provided")
        return self.service.embed_query(text)
    
    def embed_documents(self, texts: List[str]) -> List[List[float]]:
        """Embed multiple document texts."""
        return self.service.encode(texts)
