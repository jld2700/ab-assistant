"""Tests for dataset module."""

import pytest
from pathlib import Path

from src.dataset.cmrc2018_loader import CMRC2018Loader
from src.dataset.rag_converter import CMRC2018ToRAGConverter, RagSample


def test_cmrc2018_loader_init():
    """Test loader initialization."""
    loader = CMRC2018Loader(data_path="data/raw")
    assert loader.data_path == "data/raw"
    assert loader.use_huggingface is True


def test_cmrc2018_loader_local_fallback():
    """Test loader falls back to local when HuggingFace fails."""
    loader = CMRC2018Loader(data_path="data/raw", use_huggingface=False)
    assert loader.use_huggingface is False


def test_cmrc2018_get_statistics_empty():
    """Test getting statistics from empty data."""
    loader = CMRC2018Loader(data_path="data/nonexistent", use_huggingface=False)

    with pytest.raises(FileNotFoundError):
        loader.get_statistics()


def test_rag_converter_init():
    """Test RAG converter initialization."""
    converter = CMRC2018ToRAGConverter()
    assert converter.chunk_size == 500
    assert converter.chunk_overlap == 50


def test_convert_single_sample():
    """Test converting a single CMRC2018 sample to RAG format."""
    cmrc_sample = {
        "id": "test-001",
        "context": "这是一段测试文本。",
        "question": "这是什么？",
        "answers": {"text": ["测试文本"], "answer_start": [4]},
    }

    converter = CMRC2018ToRAGConverter()
    rag_sample = converter.convert_sample(cmrc_sample, document_id="doc-001")

    assert isinstance(rag_sample, RagSample)
    assert rag_sample.sample_id == "test-001"
    assert rag_sample.question == "这是什么？"
    assert rag_sample.reference_answer == "测试文本"
    assert len(rag_sample.contexts) == 1
    assert rag_sample.document_id == "doc-001"


def test_convert_dataset():
    """Test converting entire dataset."""
    mock_dataset = [
        {
            "id": "test-001",
            "context": "文本A",
            "question": "问题A",
            "answers": {"text": ["答案A"], "answer_start": [0]},
        },
        {
            "id": "test-002",
            "context": "文本B",
            "question": "问题B",
            "answers": {"text": ["答案B"], "answer_start": [0]},
        },
    ]

    converter = CMRC2018ToRAGConverter()
    rag_samples = converter.convert_dataset(mock_dataset)

    assert len(rag_samples) == 2
    assert all(isinstance(s, RagSample) for s in rag_samples)


def test_rag_sample_model():
    """Test RagSample pydantic model."""
    sample = RagSample(
        sample_id="test-001",
        question="测试问题",
        reference_answer="测试答案",
        contexts=["上下文1", "上下文2"],
        document_id="doc-001",
    )

    assert sample.sample_id == "test-001"
    assert len(sample.contexts) == 2


def test_chunk_context():
    """Test context chunking."""
    converter = CMRC2018ToRAGConverter(chunk_size=50, chunk_overlap=10)

    long_context = "这是一段很长的文本。" * 20
    chunks = converter._chunk_context(long_context)

    assert len(chunks) > 1


def test_save_and_load_rag_dataset(tmp_path):
    """Test saving and loading RAG dataset."""
    samples = [
        RagSample(
            sample_id="test-001",
            question="问题",
            reference_answer="答案",
            contexts=["上下文"],
            document_id="doc-001",
        )
    ]

    converter = CMRC2018ToRAGConverter()
    output_file = tmp_path / "test_dataset.json"

    converter.save_rag_dataset(samples, str(output_file))
    assert output_file.exists()

    loaded = converter.load_rag_dataset(str(output_file))
    assert len(loaded) == 1
    assert loaded[0].sample_id == "test-001"
