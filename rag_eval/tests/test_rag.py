"""Tests for RAG module."""

import pytest
from unittest.mock import Mock, patch

from src.rag import DocumentRetriever, RetrievalResult, AnswerGenerator, RAGPipeline, RAGResult
from src.vector_store import create_vector_store


def test_retriever_init():
    """Test retriever initialization."""
    store = create_vector_store(collection_name="test")
    retriever = DocumentRetriever(vector_store=store, top_k=3)
    assert retriever.top_k == 3
    store.clear()


def test_retriever_retrieve():
    """Test document retrieval."""
    store = create_vector_store(collection_name="test_retriever", persist_directory="data/vectors/test_retriever")
    store.clear()

    documents = [
        {"id": "doc1", "text": "Python是一种广泛使用的编程语言。", "metadata": {"topic": "python"}},
        {"id": "doc2", "text": "Java是另一种流行的编程语言。", "metadata": {"topic": "java"}},
        {"id": "doc3", "text": "苹果是常见的水果。", "metadata": {"topic": "fruit"}},
    ]
    store.add_documents(documents)

    retriever = DocumentRetriever(vector_store=store, top_k=2)
    results = retriever.retrieve("编程语言")

    assert len(results) <= 2
    assert all(isinstance(r, RetrievalResult) for r in results)
    assert results[0].rank == 1

    store.clear()


def test_generator_generate():
    """Test answer generation with mocked OpenAI client."""
    from src.rag import generator as gen_module

    mock_client = Mock()
    mock_response = Mock()
    mock_response.choices = [Mock(message=Mock(content="测试答案"))]
    mock_client.chat.completions.create.return_value = mock_response

    # Patch the OpenAI class after import
    gen_module.OpenAI = Mock(return_value=mock_client)

    generator = AnswerGenerator(model="gpt-3.5-turbo")
    result = generator.generate("测试问题", context="测试上下文")

    assert result == "测试答案"


def test_rag_pipeline_run():
    """Test RAG pipeline end-to-end with mocked OpenAI client."""
    # Setup - do this before any generator imports
    import openai
    from unittest.mock import MagicMock, patch
    import sys

    # Remove modules from cache if they exist
    modules_to_remove = [m for m in sys.modules.keys() if m.startswith("src.rag.generator")]
    for m in modules_to_remove:
        del sys.modules[m]

    mock_client = MagicMock()
    mock_response = MagicMock()
    mock_message = MagicMock()
    mock_message.content = "Python是一种编程语言"
    mock_response.choices = [MagicMock(message=mock_message)]
    mock_client.chat.completions.create.return_value = mock_response

    # Patch OpenAI
    with patch.object(openai, "OpenAI", return_value=mock_client):
        # Re-import after patching
        from src.rag.generator import AnswerGenerator
        from src.rag.pipeline import RAGPipeline

        store = create_vector_store(collection_name="test_pipeline2", persist_directory="data/vectors/test_pipeline2")
        store.clear()

        documents = [
            {"id": "doc1", "text": "Python是一种广泛使用的编程语言。"},
            {"id": "doc2", "text": "Java是面向对象的编程语言。"},
        ]
        store.add_documents(documents)

        retriever = DocumentRetriever(vector_store=store, top_k=2)
        generator = AnswerGenerator(model="gpt-3.5-turbo")
        pipeline = RAGPipeline(retriever=retriever, generator=generator)

        # Run
        result = pipeline.run("什么是Python？")

        assert result.question == "什么是Python？"
        assert result.answer == "Python是一种编程语言"
        assert len(result.retrieved_docs) > 0
        assert result.retrieval_time_ms >= 0
        assert result.generation_time_ms >= 0

        store.clear()


def test_rag_result_total_time():
    """Test RAGResult total time calculation."""
    result = RAGResult(
        question="测试",
        answer="答案",
        retrieved_docs=[],
        retrieval_time_ms=100,
        generation_time_ms=200,
    )

    assert result.total_time_ms == 300
