"""Retrieval quality metrics for RAG evaluation."""

from typing import List, Set
from pydantic import BaseModel, Field
import numpy as np
from loguru import logger

from src.rag.retriever import RetrievalResult


class RetrievalMetrics(BaseModel):
    """Retrieval quality metrics."""

    precision_at_1: float = Field(description="Precision@1")
    precision_at_3: float = Field(default=0.0, description="Precision@3")
    precision_at_5: float = Field(default=0.0, description="Precision@5")
    recall_at_1: float = Field(default=0.0, description="Recall@1")
    recall_at_3: float = Field(description="Recall@3")
    recall_at_5: float = Field(description="Recall@5")
    mrr: float = Field(description="Mean Reciprocal Rank")
    ndcg: float = Field(description="Normalized Discounted Cumulative Gain")
    map_score: float = Field(description="Mean Average Precision")


class RetrievalMetricsCalculator:
    """Calculate retrieval quality metrics."""

    def __init__(self):
        """Initialize calculator."""
        pass

    def calculate(
        self,
        retrieved: List[RetrievalResult],
        relevant_ids: Set[str],
        k_values: List[int] = [1, 3, 5],
    ) -> RetrievalMetrics:
        """
        Calculate retrieval metrics.

        Args:
            retrieved: List of retrieved documents
            relevant_ids: Set of relevant document IDs
            k_values: K values for precision/recall

        Returns:
            RetrievalMetrics object
        """
        retrieved_ids = [r.document_id for r in retrieved]

        metrics = RetrievalMetrics(
            precision_at_1=self._precision_at_k(retrieved_ids, relevant_ids, 1),
            precision_at_3=self._precision_at_k(retrieved_ids, relevant_ids, 3),
            precision_at_5=self._precision_at_k(retrieved_ids, relevant_ids, 5),
            recall_at_1=self._recall_at_k(retrieved_ids, relevant_ids, 1),
            recall_at_3=self._recall_at_k(retrieved_ids, relevant_ids, 3),
            recall_at_5=self._recall_at_k(retrieved_ids, relevant_ids, 5),
            mrr=self._mrr(retrieved_ids, relevant_ids),
            ndcg=self._ndcg(retrieved, relevant_ids),
            map_score=self._ap(retrieved_ids, relevant_ids),
        )

        return metrics

    def _precision_at_k(self, retrieved_ids: List[str], relevant_ids: Set[str], k: int) -> float:
        """Calculate Precision@K."""
        if k == 0 or not retrieved_ids:
            return 0.0

        top_k = retrieved_ids[:k]
        relevant_count = sum(1 for doc_id in top_k if doc_id in relevant_ids)
        return relevant_count / min(k, len(top_k))

    def _recall_at_k(self, retrieved_ids: List[str], relevant_ids: Set[str], k: int) -> float:
        """Calculate Recall@K."""
        if not relevant_ids:
            return 0.0

        top_k = retrieved_ids[:k]
        relevant_count = sum(1 for doc_id in top_k if doc_id in relevant_ids)
        return relevant_count / len(relevant_ids)

    def _mrr(self, retrieved_ids: List[str], relevant_ids: Set[str]) -> float:
        """Calculate Mean Reciprocal Rank."""
        for i, doc_id in enumerate(retrieved_ids):
            if doc_id in relevant_ids:
                return 1.0 / (i + 1)
        return 0.0

    def _ndcg(self, retrieved: List[RetrievalResult], relevant_ids: Set[str]) -> float:
        """Calculate Normalized Discounted Cumulative Gain."""
        if not retrieved or not relevant_ids:
            return 0.0

        # DCG
        dcg = 0.0
        for i, result in enumerate(retrieved):
            relevance = 1.0 if result.document_id in relevant_ids else 0.0
            dcg += relevance / np.log2(i + 2)  # i+2 because log2(1) = 0

        # IDCG (ideal DCG - all relevant docs at top)
        idcg = 0.0
        for i in range(min(len(relevant_ids), len(retrieved))):
            idcg += 1.0 / np.log2(i + 2)

        return dcg / idcg if idcg > 0 else 0.0

    def _ap(self, retrieved_ids: List[str], relevant_ids: Set[str]) -> float:
        """Calculate Average Precision."""
        if not relevant_ids:
            return 0.0

        precisions = []
        relevant_found = 0

        for i, doc_id in enumerate(retrieved_ids):
            if doc_id in relevant_ids:
                relevant_found += 1
                precision = relevant_found / (i + 1)
                precisions.append(precision)

        return sum(precisions) / len(relevant_ids) if precisions else 0.0

    def average(self, metrics_list: List[RetrievalMetrics]) -> RetrievalMetrics:
        """
        Calculate average of multiple RetrievalMetrics.

        Args:
            metrics_list: List of RetrievalMetrics

        Returns:
            Averaged RetrievalMetrics
        """
        if not metrics_list:
            return RetrievalMetrics(
                precision_at_1=0.0,
                precision_at_3=0.0,
                precision_at_5=0.0,
                recall_at_1=0.0,
                recall_at_3=0.0,
                recall_at_5=0.0,
                mrr=0.0,
                ndcg=0.0,
                map_score=0.0,
            )

        n = len(metrics_list)

        return RetrievalMetrics(
            precision_at_1=sum(m.precision_at_1 for m in metrics_list) / n,
            precision_at_3=sum(m.precision_at_3 for m in metrics_list) / n,
            precision_at_5=sum(m.precision_at_5 for m in metrics_list) / n,
            recall_at_1=sum(m.recall_at_1 for m in metrics_list) / n,
            recall_at_3=sum(m.recall_at_3 for m in metrics_list) / n,
            recall_at_5=sum(m.recall_at_5 for m in metrics_list) / n,
            mrr=sum(m.mrr for m in metrics_list) / n,
            ndcg=sum(m.ndcg for m in metrics_list) / n,
            map_score=sum(m.map_score for m in metrics_list) / n,
        )
