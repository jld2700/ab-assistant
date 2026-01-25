"""FAISS vector store implementation."""

from typing import List, Dict, Any, Optional
from pathlib import Path
import pickle
import numpy as np
import faiss
from loguru import logger

from src.vector_store.base import VectorStore
from src.vector_store.embeddings import SiliconFlowEmbedding
from src.config.settings import settings


class FaissVectorStore(VectorStore):
    """FAISS-based vector store with document storage."""

    def __init__(
        self,
        index_path: str = "data/vectors/faiss.index",
        embedding_model: Optional[str] = None,
    ):
        """
        Initialize FAISS vector store.

        Args:
            index_path: Path to save/load FAISS index
            embedding_model: Embedding model name (uses SiliconFlow cloud embedding)
        """
        self.index_path = Path(index_path)
        self.embedding_model_name = embedding_model or settings.embedding_model

        # Initialize index and document store
        self.index: Optional[faiss.Index] = None
        self.documents: Dict[str, Dict[str, Any]] = {}

        # Initialize encoder and index
        self._init_encoder()
        self._init_index()

        # Try to load existing index
        self._load()

        logger.info(
            f"FAISS store initialized at {self.index_path} "
            f"with cloud embedding model: {self.embedding_model_name}"
        )

    def _init_encoder(self):
        """Initialize unified embedding service (SiliconFlow cloud embedding)."""
        from src.embedding.utils import create_embedding_from_settings
        self.embedding_service = create_embedding_from_settings()
        
        # Get a single embedding to determine dimension
        test_embedding = self.embedding_service.encode_single("test")
        self.dimension = len(test_embedding)
        logger.info(f"Loaded SiliconFlow encoder: {self.embedding_service.model_name}, dimension: {self.dimension}")

    def _init_index(self):
        """Initialize FAISS index."""
        self.index = faiss.IndexFlatIP(self.dimension)

    def _encode(self, texts: List[str]) -> np.ndarray:
        """Encode texts to embeddings using unified embedding service."""
        if self.embedding_service is None:
            raise RuntimeError("Embedding service not initialized.")

        # Unified embedding service returns List[List[float]]
        embeddings = np.array(self.embedding_service.encode(texts), dtype=np.float32)
        # Normalize for cosine similarity
        faiss.normalize_L2(embeddings)
        return embeddings.astype("float32")

    def add_documents(self, documents: List[Dict[str, Any]]) -> None:
        """Add documents to the vector store."""
        if not documents:
            return

        ids = [doc["id"] for doc in documents]
        texts = [doc["text"] for doc in documents]

        # Encode
        embeddings = self._encode(texts)

        # Add to index
        start_idx = self.index.ntotal
        self.index.add(embeddings)

        # Store documents
        for i, (doc_id, doc) in enumerate(zip(ids, documents)):
            self.documents[doc_id] = {
                **doc,
                "index": start_idx + i,
            }

        logger.info(f"Added {len(documents)} documents to FAISS index")

    def search(self, query: str, top_k: int = 5, **kwargs) -> List[Dict[str, Any]]:
        """Search for similar documents."""
        if self.index.ntotal == 0:
            return []

        # Encode query
        query_embedding = self._encode([query])

        # Search
        scores, indices = self.index.search(query_embedding, min(top_k, self.index.ntotal))

        # Format results
        results = []
        id_to_doc = {v["index"]: k for k, v in self.documents.items()}

        for score, idx in zip(scores[0], indices[0]):
            if idx >= 0:
                doc_id = id_to_doc.get(idx)
                if doc_id and doc_id in self.documents:
                    doc = self.documents[doc_id]
                    results.append(
                        {
                            "doc_id": doc_id,
                            "text": doc.get("text", ""),
                            "score": float(score),
                            "metadata": doc.get("metadata", {}),
                        }
                    )

        return results

    def delete(self, doc_ids: List[str]) -> None:
        """Delete documents by IDs (requires rebuild)."""
        remaining_docs = [doc for doc_id, doc in self.documents.items() if doc_id not in doc_ids]

        self.clear()
        if remaining_docs:
            self.add_documents(remaining_docs)

        logger.info(f"Deleted {len(doc_ids)} documents (rebuilt index)")

    def count(self) -> int:
        """Return the number of documents in the store."""
        return self.index.ntotal if self.index else 0

    def clear(self) -> None:
        """Clear all documents from the store."""
        self._init_index()
        self.documents.clear()
        logger.info("Cleared FAISS index")

    def persist(self) -> None:
        """Persist the store to disk."""
        if self.index is None:
            return

        self.index_path.parent.mkdir(parents=True, exist_ok=True)

        # Save index
        faiss.write_index(self.index, str(self.index_path))

        # Save documents
        doc_path = self.index_path.with_suffix(".pkl")
        with open(doc_path, "wb") as f:
            pickle.dump(self.documents, f)

        logger.info(f"Persisted FAISS index to {self.index_path}")

    def _load(self) -> None:
        """Load existing index from disk."""
        if not self.index_path.exists():
            return

        try:
            self.index = faiss.read_index(str(self.index_path))

            doc_path = self.index_path.with_suffix(".pkl")
            if doc_path.exists():
                with open(doc_path, "rb") as f:
                    self.documents = pickle.load(f)

            logger.info(f"Loaded FAISS index with {self.index.ntotal} documents")
        except Exception as e:
            logger.warning(f"Failed to load FAISS index: {e}")
