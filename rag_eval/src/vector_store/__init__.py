"""Vector store factory and implementations."""

from src.vector_store.base import VectorStore
from src.vector_store.chroma_store import ChromaVectorStore
from src.vector_store.faiss_store import FaissVectorStore
from src.config.settings import settings


def create_vector_store(**kwargs) -> VectorStore:
    """
    Create a vector store based on settings.

    Returns:
        VectorStore instance (uses SiliconFlow cloud embedding)
    """
    store_type = kwargs.pop("store_type", settings.vector_store_type)

    if store_type == "chroma":
        return ChromaVectorStore(**kwargs)
    elif store_type == "faiss":
        return FaissVectorStore(**kwargs)
    else:
        raise ValueError(f"Unknown vector store type: {store_type}")


__all__ = ["VectorStore", "ChromaVectorStore", "FaissVectorStore", "create_vector_store"]
