"""Tests for evaluation module."""

import pytest

from src.evaluation import (
    RetrievalMetricsCalculator,
    RetrievalMetrics,
    GenerationMetricsCalculator,
    PerformanceTracker,
    PerformanceMetrics,
)
from src.rag import RetrievalResult


def test_retrieval_metrics_calculator():
    """Test retrieval metrics calculation."""
    calculator = RetrievalMetricsCalculator()

    # Mock retrieved results
    retrieved = [
        RetrievalResult(
            document_id="doc1",
            content="content1",
            score=0.9,
            rank=1,
            metadata={},
        ),
        RetrievalResult(
            document_id="doc2",
            content="content2",
            score=0.8,
            rank=2,
            metadata={},
        ),
        RetrievalResult(
            document_id="doc3",
            content="content3",
            score=0.7,
            rank=3,
            metadata={},
        ),
        RetrievalResult(
            document_id="doc4",
            content="content4",
            score=0.6,
            rank=4,
            metadata={},
        ),
        RetrievalResult(
            document_id="doc5",
            content="content5",
            score=0.5,
            rank=5,
            metadata={},
        ),
    ]

    # Ground truth: doc1, doc3, doc4 are relevant
    relevant_ids = {"doc1", "doc3", "doc4"}

    metrics = calculator.calculate(retrieved, relevant_ids, k_values=[1, 3, 5])

    assert metrics.precision_at_1 > 0
    assert metrics.recall_at_3 > 0
    assert metrics.ndcg > 0
    assert metrics.mrr > 0


def test_retrieval_metrics_average():
    """Test averaging retrieval metrics."""
    calculator = RetrievalMetricsCalculator()

    metrics_list = [
        RetrievalMetrics(
            precision_at_1=1.0,
            recall_at_5=0.6,
            ndcg=0.8,
            mrr=1.0,
            map_score=0.7,
            precision_at_3=0.7,
            precision_at_5=0.6,
            recall_at_1=0.2,
            recall_at_3=0.5,
        ),
        RetrievalMetrics(
            precision_at_1=0.0,
            recall_at_5=0.4,
            ndcg=0.5,
            mrr=0.0,
            map_score=0.3,
            precision_at_3=0.3,
            precision_at_5=0.4,
            recall_at_1=0.0,
            recall_at_3=0.2,
        ),
    ]

    avg = calculator.average(metrics_list)

    assert avg.precision_at_1 == 0.5
    assert avg.recall_at_5 == 0.5


def test_generation_metrics_exact_match():
    """Test exact match calculation."""
    calculator = GenerationMetricsCalculator()

    score = calculator.exact_match("Python是编程语言", "Python是编程语言")
    assert score == 1.0

    score = calculator.exact_match("Python是编程语言", "Java是编程语言")
    assert score == 0.0


def test_generation_metrics_f1():
    """Test F1 score calculation."""
    calculator = GenerationMetricsCalculator()

    # Exact match
    score = calculator.f1_score("Python是一种编程语言", "Python是一种编程语言")
    assert score > 0.8

    # Partial match
    score = calculator.f1_score("Python是编程语言", "Python是一种广泛使用的编程语言")
    assert score > 0.5


def test_generation_metrics_all():
    """Test all generation metrics."""
    calculator = GenerationMetricsCalculator()

    metrics = calculator.calculate_all(
        generated="Python是一种广泛使用的高级编程语言。",
        reference="Python是一种高级编程语言。",
    )

    assert metrics["exact_match"] >= 0
    assert metrics["f1"] >= 0
    assert metrics["bleu"] >= 0


def test_performance_tracker():
    """Test performance tracking."""
    import time
    tracker = PerformanceTracker()

    # Track some operations with small delay
    tracker.start("retrieval")
    time.sleep(0.001)
    tracker.end("retrieval")

    tracker.start("generation")
    time.sleep(0.001)
    tracker.end("generation")

    metrics = tracker.get_summary()

    assert metrics["retrieval"]["count"] == 1
    assert metrics["retrieval"]["total_ms"] >= 0
    assert metrics["generation"]["count"] == 1


def test_performance_metrics_aggregation():
    """Test aggregating performance metrics."""
    import time
    tracker = PerformanceTracker()

    for _ in range(5):
        tracker.start("test")
        time.sleep(0.001)
        tracker.end("test")

    summary = tracker.get_summary()

    assert summary["test"]["count"] == 5
    assert summary["test"]["avg_ms"] >= 0
    assert summary["test"]["min_ms"] <= summary["test"]["max_ms"]


def test_retrieval_metrics_empty():
    """Test retrieval metrics with empty results."""
    calculator = RetrievalMetricsCalculator()

    retrieved = []
    relevant_ids = {"doc1"}

    metrics = calculator.calculate(retrieved, relevant_ids)

    assert metrics.precision_at_1 == 0.0
    assert metrics.mrr == 0.0
