"""ChromaDB vector store implementation."""

from typing import List, Dict, Any, Optional
from pathlib import Path
import chromadb
from chromadb.config import Settings as ChromaSettings
from loguru import logger

from src.vector_store.base import VectorStore
from src.vector_store.embeddings import SiliconFlowEmbedding
from src.config.settings import settings


class ChromaVectorStore(VectorStore):
    """ChromaDB-based vector store with SiliconFlow cloud embedding."""

    def __init__(
        self,
        collection_name: str = "rag_documents",
        persist_directory: Optional[str] = None,
        embedding_model: Optional[str] = None,
    ):
        """
        Initialize Chroma vector store.

        Args:
            collection_name: Name of the Chroma collection
            persist_directory: Directory to persist data
            embedding_model: Custom embedding model name (uses SiliconFlow cloud embedding)
        """
        self.collection_name = collection_name
        self.persist_directory = persist_directory or settings.chroma_persist_directory
        self.embedding_model_name = embedding_model or settings.embedding_model

        # Sanitize model name for use in collection name
        suffix = self.embedding_model_name.replace("/", "_").replace("\\", "_")
        self.collection_name = f"{collection_name}_cloud_{suffix}"

        # Initialize Chroma client
        Path(self.persist_directory).mkdir(parents=True, exist_ok=True)

        self.client = chromadb.PersistentClient(
            path=self.persist_directory,
            settings=ChromaSettings(anonymized_telemetry=False),
        )

        # Initialize unified embedding service
        from src.embedding.utils import create_embedding_from_settings
        self.embedding_service = create_embedding_from_settings()
        
        # Create Chroma-compatible embedding function wrapper
        class ChromaEmbeddingFunction:
            def __init__(self, service):
                self.service = service
                
            def __call__(self, input: List[str]) -> List[List[float]]:
                return self.service.encode(input)
                
            def name(self) -> str:
                return self.service.provider_name + "_" + self.service.model_name
        
        self.embedding_function = ChromaEmbeddingFunction(self.embedding_service)

        # Get or create collection with custom embedding function
        # Note: Use self.collection_name to ensure consistent collection naming
        self.collection = self.client.get_or_create_collection(
            name=self.collection_name,
            metadata={"hnsw:space": "cosine"},
            embedding_function=self.embedding_function,
        )

        logger.info(
            f"Chroma store initialized: {collection_name} at {self.persist_directory} "
            f"with cloud embedding model: {self.embedding_model_name}"
        )

    def add_documents(self, documents: List[Dict[str, Any]]) -> None:
        """Add documents to the vector store."""
        if not documents:
            return

        ids = [doc["id"] for doc in documents]
        texts = [doc["text"] for doc in documents]
        # ChromaDB doesn't accept empty metadata, use None instead
        metadatas = [doc.get("metadata") or None for doc in documents]

        # Add to collection
        self.collection.add(
            ids=ids,
            documents=texts,
            metadatas=metadatas,
        )

        logger.info(f"Added {len(documents)} documents to {self.collection_name}")

    def search(
        self,
        query: str,
        top_k: int = 5,
        filter: Optional[Dict[str, Any]] = None,
    ) -> List[Dict[str, Any]]:
        """Search for similar documents."""
        try:
            query_embedding = self.embedding_service.encode_single(query)
            if not isinstance(query_embedding, (list, tuple)):
                logger.error(f"Query embedding is not a list/tuple: {type(query_embedding)}")
                return []
                
            query_embedding = [float(x) for x in query_embedding]
            
        except Exception as e:
            logger.error(f"Failed to generate query embedding: {e}")
            return []
        
        results = self.collection.query(
            query_embeddings=[query_embedding],
            n_results=top_k,
            where=filter,
        )

        # Format results
        formatted = []
        if results["ids"] and results["ids"][0]:
            for i, doc_id in enumerate(results["ids"][0]):
                formatted.append(
                    {
                        "doc_id": doc_id,
                        "text": results["documents"][0][i] if results["documents"] else "",
                        "score": 1 - results["distances"][0][i] if results.get("distances") else 0.0,
                        "metadata": results["metadatas"][0][i] if results.get("metadatas") else {},
                    }
                )

        return formatted

    def delete(self, doc_ids: List[str]) -> None:
        """Delete documents by IDs."""
        self.collection.delete(ids=doc_ids)
        logger.info(f"Deleted {len(doc_ids)} documents from {self.collection_name}")

    def count(self) -> int:
        """Return the number of documents in the store."""
        return self.collection.count()

    def clear(self) -> None:
        """Clear all documents from the store."""
        try:
            # Try to delete the collection if it exists
            self.client.delete_collection(name=self.collection_name)
        except Exception:
            # Collection doesn't exist, that's ok - just log it
            logger.debug(f"Collection {self.collection_name} does not exist yet, will create new one")

        # Always create a fresh collection
        self.collection = self.client.get_or_create_collection(
            name=self.collection_name,
            metadata={"hnsw:space": "cosine"},
            embedding_function=self.embedding_function,
        )
        logger.info(f"Cleared collection {self.collection_name}")

    def persist(self) -> None:
        """Persist the store to disk."""
        logger.info(f"Persisted {self.collection_name} to {self.persist_directory}")
