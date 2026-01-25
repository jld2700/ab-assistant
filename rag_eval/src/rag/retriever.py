"""Document retrieval for RAG pipeline."""

from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
from loguru import logger

from src.vector_store.base import VectorStore


class RetrievalResult(BaseModel):
    """Result from document retrieval."""

    document_id: str = Field(description="Document ID")
    content: str = Field(description="Document text content")
    score: float = Field(description="Similarity score", ge=0, le=1)
    rank: int = Field(description="Rank position", ge=1)
    metadata: Dict[str, Any] = Field(default_factory=dict, description="Document metadata")


class DocumentRetriever:
    """Retrieves documents for RAG pipeline."""

    def __init__(
        self,
        vector_store: VectorStore,
        top_k: int = 5,
        score_threshold: float = 0.0,
    ):
        """
        Initialize document retriever.

        Args:
            vector_store: Vector store to search
            top_k: Number of documents to retrieve
            score_threshold: Minimum similarity score
        """
        self.vector_store = vector_store
        self.top_k = top_k
        self.score_threshold = score_threshold

    def retrieve(self, query: str, filters: Optional[Dict[str, Any]] = None) -> List[RetrievalResult]:
        """
        Retrieve documents for a query.

        Args:
            query: Search query
            filters: Optional metadata filters

        Returns:
            List of RetrievalResult objects, sorted by score
        """
        # Search vector store
        raw_results = self.vector_store.search(query, top_k=self.top_k * 2, filter=filters)

        # Filter by threshold
        filtered = [r for r in raw_results if r["score"] >= self.score_threshold]

        # Take top_k
        top_results = filtered[: self.top_k]

        # Format results
        results = []
        for i, raw in enumerate(top_results):
            metadata = raw.get("metadata") or {}
            results.append(
                RetrievalResult(
                    document_id=raw["doc_id"],
                    content=raw["text"],
                    score=raw["score"],
                    rank=i + 1,
                    metadata=metadata if isinstance(metadata, dict) else {},
                )
            )

        logger.debug(f"Retrieved {len(results)} documents for query: {query[:50]}...")
        return results

    def retrieve_batch(
        self, queries: List[str], filters: Optional[Dict[str, Any]] = None
    ) -> List[List[RetrievalResult]]:
        """
        Retrieve documents for multiple queries.

        Args:
            queries: List of search queries
            filters: Optional metadata filters

        Returns:
            List of retrieval result lists
        """
        results = []
        for query in queries:
            results.append(self.retrieve(query, filters))
        return results

    def get_context_string(self, results: List[RetrievalResult], separator: str = "\n\n") -> str:
        """
        Convert retrieval results to context string.

        Args:
            results: Retrieval results
            separator: Separator between documents

        Returns:
            Concatenated context string
        """
        contexts = [f"[文档 {r.rank}] {r.content}" for r in results]
        return separator.join(contexts)
