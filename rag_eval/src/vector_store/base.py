"""Base interface for vector store implementations."""

from abc import ABC, abstractmethod
from typing import List, Dict, Any


class VectorStore(ABC):
    """Abstract base class for vector stores."""

    @abstractmethod
    def add_documents(self, documents: List[Dict[str, Any]]) -> None:
        """
        Add documents to the vector store.

        Args:
            documents: List of documents with 'id', 'text', and optional 'metadata'
        """
        pass

    @abstractmethod
    def search(self, query: str, top_k: int = 5, **kwargs) -> List[Dict[str, Any]]:
        """
        Search for similar documents.

        Args:
            query: Search query text
            top_k: Number of results to return
            **kwargs: Additional search parameters

        Returns:
            List of search results with 'doc_id', 'text', 'score', 'metadata'
        """
        pass

    @abstractmethod
    def delete(self, doc_ids: List[str]) -> None:
        """Delete documents by IDs."""
        pass

    @abstractmethod
    def count(self) -> int:
        """Return the number of documents in the store."""
        pass

    @abstractmethod
    def clear(self) -> None:
        """Clear all documents from the store."""
        pass

    @abstractmethod
    def persist(self) -> None:
        """Persist the store to disk."""
        pass
