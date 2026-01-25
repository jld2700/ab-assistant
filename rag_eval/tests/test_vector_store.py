"""Tests for vector store module."""

import pytest

from src.vector_store import create_vector_store


def test_create_vector_store_chroma():
    """Test creating Chroma vector store."""
    store = create_vector_store(collection_name="test", persist_directory="data/vectors/test_chroma")
    assert store is not None
    assert store.collection_name == "test"

    # Clean up
    store.clear()


def test_create_vector_store_faiss():
    """Test creating FAISS vector store."""
    store = create_vector_store(store_type="faiss", index_path="data/vectors/test_faiss.index")
    assert store is not None

    # Clean up
    store.clear()


def test_chroma_add_and_search():
    """Test Chroma add and search."""
    store = create_vector_store(
        collection_name="test_add_search",
        persist_directory="data/vectors/test_add_search"
    )
    store.clear()

    documents = [
        {"id": "doc1", "text": "Python是一种编程语言。", "metadata": {"topic": "python"}},
        {"id": "doc2", "text": "Java是另一种编程语言。", "metadata": {"topic": "java"}},
        {"id": "doc3", "text": "苹果是一种水果。", "metadata": {"topic": "fruit"}},
    ]

    store.add_documents(documents)
    assert store.count() == 3

    # Search
    results = store.search("编程语言", top_k=2)
    assert len(results) <= 2
    assert all("doc_id" in r for r in results)

    store.clear()


def test_vector_store_clear():
    """Test clearing vector store."""
    store = create_vector_store(
        collection_name="test_clear",
        persist_directory="data/vectors/test_clear"
    )
    store.clear()

    store.add_documents([{"id": "doc1", "text": "测试文本", "metadata": {}}])
    assert store.count() == 1

    store.clear()
    assert store.count() == 0
