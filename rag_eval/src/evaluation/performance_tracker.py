"""Performance tracking for RAG evaluation."""

from typing import Dict, List
from pydantic import BaseModel, Field
from time import time
from loguru import logger


class PerformanceMetrics(BaseModel):
    """Performance metrics for a component."""

    count: int = Field(description="Number of operations")
    total_ms: float = Field(description="Total time in milliseconds")
    avg_ms: float = Field(description="Average time in milliseconds")
    min_ms: float = Field(description="Minimum time in milliseconds")
    max_ms: float = Field(description="Maximum time in milliseconds")
    p50_ms: float = Field(default=0.0, description="50th percentile time")
    p95_ms: float = Field(default=0.0, description="95th percentile time")
    p99_ms: float = Field(default=0.0, description="99th percentile time")


class PerformanceTracker:
    """Track performance metrics during evaluation."""

    def __init__(self):
        """Initialize tracker."""
        self._timings: Dict[str, List[float]] = {}
        self._start_times: Dict[str, float] = {}

    def start(self, operation: str) -> None:
        """
        Start timing an operation.

        Args:
            operation: Operation name
        """
        self._start_times[operation] = time()

    def end(self, operation: str) -> float:
        """
        End timing an operation.

        Args:
            operation: Operation name

        Returns:
            Elapsed time in milliseconds
        """
        if operation not in self._start_times:
            logger.warning(f"No start time found for operation: {operation}")
            return 0.0

        elapsed_ms = (time() - self._start_times[operation]) * 1000
        del self._start_times[operation]

        if operation not in self._timings:
            self._timings[operation] = []

        self._timings[operation].append(elapsed_ms)
        return elapsed_ms

    def get_summary(self) -> Dict[str, Dict]:
        """
        Get performance summary for all operations.

        Returns:
            Dictionary with performance metrics per operation
        """
        summary = {}

        for operation, timings in self._timings.items():
            if not timings:
                continue

            timings_sorted = sorted(timings)

            summary[operation] = {
                "count": len(timings),
                "total_ms": sum(timings),
                "avg_ms": sum(timings) / len(timings),
                "min_ms": min(timings),
                "max_ms": max(timings),
                "p50_ms": timings_sorted[int(len(timings) * 0.5)],
                "p95_ms": timings_sorted[int(len(timings) * 0.95)],
                "p99_ms": timings_sorted[int(len(timings) * 0.99)],
            }

        return summary

    def get_metrics(self, operation: str) -> PerformanceMetrics:
        """
        Get performance metrics for a specific operation.

        Args:
            operation: Operation name

        Returns:
            PerformanceMetrics object
        """
        if operation not in self._timings or not self._timings[operation]:
            return PerformanceMetrics(
                count=0, total_ms=0, avg_ms=0, min_ms=0, max_ms=0
            )

        timings = self._timings[operation]
        timings_sorted = sorted(timings)

        return PerformanceMetrics(
            count=len(timings),
            total_ms=sum(timings),
            avg_ms=sum(timings) / len(timings),
            min_ms=min(timings),
            max_ms=max(timings),
            p50_ms=timings_sorted[int(len(timings) * 0.5)],
            p95_ms=timings_sorted[int(len(timings) * 0.95)],
            p99_ms=timings_sorted[int(len(timings) * 0.99)],
        )

    def reset(self) -> None:
        """Reset all tracked timings."""
        self._timings.clear()
        self._start_times.clear()

    def merge(self, other: "PerformanceTracker") -> None:
        """
        Merge another tracker into this one.

        Args:
            other: Another PerformanceTracker
        """
        for operation, timings in other._timings.items():
            if operation not in self._timings:
                self._timings[operation] = []
            self._timings[operation].extend(timings)
