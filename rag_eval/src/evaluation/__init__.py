"""Evaluation metrics and runners."""

from src.evaluation.retrieval_metrics import RetrievalMetrics, RetrievalMetricsCalculator
from src.evaluation.generation_metrics import GenerationMetricsCalculator
from src.evaluation.performance_tracker import PerformanceTracker, PerformanceMetrics
from src.evaluation.runner import EvaluationRunner

try:
    from src.evaluation.ragas_evaluator import RagasEvaluator
    RAGAS_AVAILABLE = True
except ImportError:
    RAGAS_AVAILABLE = False

__all__ = [
    "RetrievalMetrics",
    "RetrievalMetricsCalculator",
    "GenerationMetricsCalculator",
    "PerformanceTracker",
    "PerformanceMetrics",
    "EvaluationRunner",
]

if RAGAS_AVAILABLE:
    __all__.append("RagasEvaluator")
