"""Evaluation runner orchestrating the full evaluation process."""

import time
from typing import List, Dict, Any
from pathlib import Path
import json
from loguru import logger

from src.dataset.rag_converter import RagSample
from src.vector_store.base import VectorStore
from src.rag.pipeline import RAGPipeline
from src.evaluation.retrieval_metrics import RetrievalMetricsCalculator
from src.evaluation.generation_metrics import GenerationMetricsCalculator
from src.evaluation.performance_tracker import PerformanceTracker

# Try to import RAGAS evaluator
try:
    from src.evaluation.ragas_evaluator import RagasEvaluator
    RAGAS_AVAILABLE = True
except ImportError:
    RAGAS_AVAILABLE = False


class EvaluationRunner:
    """Orchestrates the full RAG evaluation process."""

    def __init__(
        self,
        pipeline: RAGPipeline,
        vector_store: VectorStore,
        output_dir: str = "reports",
        use_ragas: bool = True,
        embedding_model: str = None,
        ragas_llm_model: str = None,
        ragas_llm_api_key: str = None,
    ):
        """
        Initialize evaluation runner.

        Args:
            pipeline: RAG pipeline to evaluate
            vector_store: Vector store for indexing
            output_dir: Output directory for reports
            use_ragas: Whether to use RAGAS metrics (if available)
            embedding_model: Embedding model name used for retrieval
            ragas_llm_model: LLM model for RAGAS evaluation
            ragas_llm_api_key: LLM API key for RAGAS evaluation
        """
        self.pipeline = pipeline
        self.vector_store = vector_store
        self.output_dir = output_dir
        self.use_ragas = use_ragas and RAGAS_AVAILABLE
        self.embedding_model = embedding_model or "unknown"

        # Initialize evaluators
        self.retrieval_eval = RetrievalMetricsCalculator()
        self.generation_eval = GenerationMetricsCalculator()
        self.perf_tracker = PerformanceTracker()

        # Initialize RAGAS evaluator if available
        self.ragas_eval = None
        if self.use_ragas:
            try:
                self.ragas_eval = RagasEvaluator(
                    metrics=["faithfulness", "answer_relevancy", "context_precision", "context_recall"],
                    llm_model=ragas_llm_model,
                    llm_api_key=ragas_llm_api_key,
                )
                logger.info("RAGAS evaluator initialized")
            except Exception as e:
                logger.warning(f"Failed to initialize RAGAS evaluator: {e}")
                self.ragas_eval = None

    def run(
        self,
        samples: List[RagSample],
        top_k: int = 5,
    ) -> Dict[str, Any]:
        """
        Run full evaluation.

        Args:
            samples: List of RAG samples
            top_k: Number of documents to retrieve

        Returns:
            Evaluation report dictionary
        """
        import traceback
        logger.info(f"Starting evaluation on {len(samples)} samples...")

        try:
            # Index documents
            logger.info("Step 1: Indexing documents...")
            self._index_documents(samples)
            logger.info("Step 1 completed: Documents indexed")

            # Run pipeline
            logger.info("Step 2: Running RAG pipeline...")
            results = self._run_pipeline(samples)
            logger.info(f"Step 2 completed: Pipeline processed {len(results)} results")

            # Calculate metrics
            logger.info("Step 3: Calculating metrics...")
            report = self._generate_report(samples, results, top_k)
            logger.info("Step 3 completed: Metrics calculated")

            # Save report
            logger.info("Step 4: Saving report...")
            self._save_report(report)
            logger.info("Step 4 completed: Report saved")

            return report

        except Exception as e:
            logger.error(f"Evaluation failed: {e}")
            logger.error(f"Error type: {type(e).__name__}")
            logger.error(f"Traceback:\n{traceback.format_exc()}")
            raise

    def _index_documents(self, samples: List[RagSample]) -> None:
        """Index documents from samples with batching."""
        logger.info("Indexing documents...")

        all_docs = []
        for sample in samples:
            if not sample.contexts:
                logger.warning(f"Sample {sample.sample_id} has no contexts, skipping")
                continue
            for i, context in enumerate(sample.contexts):
                if not context or not context.strip():
                    continue
                all_docs.append({
                    "id": f"{sample.document_id}_chunk_{i}",
                    "text": context,
                    "metadata": {"sample_id": sample.sample_id, "document_id": sample.document_id},
                })

        if not all_docs:
            logger.warning("No documents to index! All samples may have empty contexts.")
            return

        self.vector_store.clear()
        
        # Process documents in batches to avoid HTTP 413 error
        batch_size = 50  # Conservative batch size
        total_docs = len(all_docs)
        logger.info(f"Processing {total_docs} documents in batches of {batch_size}")
        
        for i in range(0, total_docs, batch_size):
            batch = all_docs[i:i + batch_size]
            try:
                self.vector_store.add_documents(batch)
                logger.info(f"Indexed batch {i//batch_size + 1}: {len(batch)} documents ({i + len(batch)}/{total_docs})")
            except Exception as e:
                logger.error(f"Failed to index batch {i//batch_size + 1}: {e}")
                # Continue with next batch to avoid complete failure
        
        logger.info(f"Indexed {total_docs} document chunks in {total_docs//batch_size + 1} batches")

    def _run_pipeline(self, samples: List[RagSample]) -> List:
        """Run RAG pipeline on all samples."""
        results = []

        for i, sample in enumerate(samples):
            logger.info(f"Processing {i+1}/{len(samples)}: {sample.sample_id}")

            self.perf_tracker.start("total")
            try:
                result = self.pipeline.run(sample.question)
                results.append(result)
            except Exception as e:
                logger.error(f"Failed to process sample {i+1}: {e}")
                # Add a failed result placeholder
                from src.rag.pipeline import RAGResult
                results.append(RAGResult(
                    question=sample.question,
                    answer="",
                    retrieved_docs=[],
                    retrieval_time_ms=0,
                    generation_time_ms=0,
                    error=str(e),
                ))
            finally:
                self.perf_tracker.end("total")

        return results

    def _generate_report(self, samples: List, results: List, top_k: int) -> Dict[str, Any]:
        """Generate evaluation report."""
        logger.info("Generating evaluation report...")

        return {
            "run_id": f"eval_{int(time.time())}",
            "timestamp": time.strftime("%Y-%m-%d %H:%M:%S"),
            "num_samples": len(samples),
            "config": {
                "top_k": top_k,
                "embedding_model": self.embedding_model,
                "llm_model": getattr(self.pipeline.generator, "model", "unknown"),
            },
            "metrics": self._compute_all_metrics(samples, results),
        }

    def _compute_all_metrics(self, samples: List, results: List) -> Dict[str, Any]:
        """Compute all evaluation metrics."""
        logger.info("Computing retrieval metrics...")
        metrics = {
            "retrieval": self._compute_retrieval_metrics(samples, results),
        }
        logger.info("Retrieval metrics computed")

        logger.info("Computing generation metrics...")
        try:
            import traceback
            metrics["generation"] = self._compute_generation_metrics(samples, results)
            logger.info("Generation metrics computed")
        except Exception as e:
            logger.error(f"Generation metrics failed: {e}")
            logger.error(f"Traceback:\n{traceback.format_exc()}")
            metrics["generation"] = {}

        logger.info("Computing performance metrics...")
        metrics["performance"] = self.perf_tracker.get_summary()
        logger.info("Performance metrics computed")

        # Add RAGAS metrics if available
        if self.ragas_eval is not None:
            logger.info("Computing RAGAS metrics...")
            ragas_result = self._compute_ragas_metrics(samples, results)
            if ragas_result:
                metrics["ragas"] = ragas_result
            logger.info("RAGAS metrics computed")

        return metrics

    def _compute_retrieval_metrics(self, samples: List, results: List) -> Dict:
        """Compute retrieval metrics."""
        metrics_list = []

        for result, sample in zip(results, samples):
            relevant_ids = {sample.document_id}
            metrics = self.retrieval_eval.calculate(
                result.retrieved_docs, relevant_ids, k_values=[1, 3, 5]
            )
            metrics_list.append(metrics)

        avg = self.retrieval_eval.average(metrics_list)

        return {
            "precision_at_1": avg.precision_at_1,
            "precision_at_3": avg.precision_at_3,
            "precision_at_5": avg.precision_at_5,
            "recall_at_3": avg.recall_at_3,
            "recall_at_5": avg.recall_at_5,
            "mrr": avg.mrr,
            "ndcg": avg.ndcg,
            "map": avg.map_score,
        }

    def _compute_generation_metrics(self, samples: List, results: List) -> Dict:
        """Compute generation metrics."""
        logger.info(f"Calculating generation metrics for {len(results)} samples")
        logger.info(f"Generation evaluator type: {type(self.generation_eval)}")
        logger.info(f"Has calculate_batch: {hasattr(self.generation_eval, 'calculate_batch')}")

        generated = [r.answer for r in results]
        references = [s.reference_answer for s in samples]
        logger.info(f"Generated answers count: {len(generated)}, References count: {len(references)}")

        result = self.generation_eval.calculate_batch(generated, references)
        logger.info(f"Generation metrics result type: {type(result)}")
        return result

    def _compute_ragas_metrics(self, samples: List, results: List) -> Dict:
        """Compute RAGAS metrics."""
        if self.ragas_eval is None:
            return {}

        logger.info(f"Starting RAGAS evaluation with {len(results)} samples")
        ragas_result = self.ragas_eval.evaluate_batch(results, samples)
        logger.info(f"RAGAS evaluation completed successfully")
        return ragas_result.get("metrics", {})

    def _save_report(self, report: Dict[str, Any]) -> None:
        """Save evaluation report to file."""
        output_path = Path(self.output_dir)
        output_path.mkdir(parents=True, exist_ok=True)

        report_file = output_path / f"evaluation_report_{int(time.time())}.json"
        with open(report_file, "w", encoding="utf-8") as f:
            json.dump(report, f, ensure_ascii=False, indent=2)

        logger.info(f"Report saved to {report_file}")
