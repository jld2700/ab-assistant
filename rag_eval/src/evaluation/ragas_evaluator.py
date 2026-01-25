"""RAGAS-based evaluation for RAG systems."""

from typing import Dict, List, Optional
from loguru import logger

try:
    from ragas import evaluate
    from datasets import Dataset

    # Import metric classes - suppress deprecation warnings
    import warnings
    with warnings.catch_warnings():
        warnings.filterwarnings("ignore", category=DeprecationWarning)
        from ragas.metrics import (
            Faithfulness,
            AnswerRelevancy,
            ContextPrecision,
            ContextRecall,
        )

    RAGAS_AVAILABLE = True
except ImportError:
    RAGAS_AVAILABLE = False
    Faithfulness = None
    AnswerRelevancy = None
    ContextPrecision = None
    ContextRecall = None
    logger.warning("RAGAS not available. Install with: pip install ragas")

from src.dataset.rag_converter import RagSample
from src.rag.pipeline import RAGResult


class RagasEvaluator:
    """Evaluator using RAGAS framework."""

    def __init__(
        self,
        metrics: List[str] | None = None,
        batch_size: int = 10,
        llm_model: Optional[str] = None,
        llm_api_key: Optional[str] = None,
        llm_base_url: Optional[str] = None,
    ):
        """
        Initialize RAGAS evaluator.

        Args:
            metrics: List of metric names to compute
            batch_size: Batch size for evaluation
            llm_model: LLM model name for RAGAS metrics (e.g., "deepseek-chat")
            llm_api_key: LLM API key
            llm_base_url: LLM API base URL
        """
        if not RAGAS_AVAILABLE:
            raise ImportError("RAGAS is not installed. Install with: pip install ragas")

        self.metrics = metrics or ["faithfulness", "answer_relevancy"]
        self.batch_size = batch_size

        # Configure LLM and embeddings for RAGAS
        self.ragas_llm = None
        self.ragas_embeddings = None
        self._configure_llm(llm_model, llm_api_key, llm_base_url)

        # Create metric instances with appropriate settings for DeepSeek
        # DeepSeek only supports n=1, so we minimize generation parameters
        faithfulness_metric = Faithfulness()
        answer_relevancy_metric = AnswerRelevancy(strictness=1)  # Set strictness=1 to avoid n>1
        context_precision_metric = ContextPrecision()
        context_recall_metric = ContextRecall()

        # Configure metrics to use minimal n value for DeepSeek compatibility
        # Some metrics may internally override n, so we set it explicitly
        for metric in [faithfulness_metric, answer_relevancy_metric]:
            if hasattr(metric, 'n'):
                metric.n = 1

        # Map metric names to RAGAS metric instances
        self.metric_map = {
            "faithfulness": faithfulness_metric,
            "answer_relevancy": answer_relevancy_metric,
            "context_precision": context_precision_metric,
            "context_recall": context_recall_metric,
        }

        # Configure LLM and embeddings for the metrics
        faithfulness_metric.llm = self.ragas_llm
        answer_relevancy_metric.llm = self.ragas_llm
        faithfulness_metric.embeddings = self.ragas_embeddings
        answer_relevancy_metric.embeddings = self.ragas_embeddings
        context_precision_metric.embeddings = self.ragas_embeddings
        context_recall_metric.embeddings = self.ragas_embeddings

        # Log metric types for debugging
        logger.info(f"RAGAS metrics loaded:")
        for name, metric in self.metric_map.items():
            logger.info(f"  {name}: {type(metric).__name__} - callable: {callable(metric)}")

    def _configure_llm(
        self,
        model: Optional[str] = None,
        api_key: Optional[str] = None,
        base_url: Optional[str] = None,
    ) -> None:
        """
        Configure LLM for RAGAS metrics.

        Args:
            model: LLM model name
            api_key: LLM API key
            base_url: LLM API base URL
        """
        from src.config.settings import settings

        # Use provided values or fall back to settings
        model = model or getattr(settings, 'deepseek_model', 'deepseek-chat')
        api_key = api_key or getattr(settings, 'deepseek_api_key', None)
        base_url = base_url or getattr(settings, 'deepseek_base_url', 'https://api.deepseek.com/v1')

        if not api_key:
            raise ValueError(
                "No API key provided for RAGAS LLM. "
                "Set DEEPSEEK_API_KEY in environment or pass llm_api_key parameter."
            )

        # Create LangChain LLM for DeepSeek
        from langchain_openai import ChatOpenAI
        langchain_llm = ChatOpenAI(
            model=model,
            api_key=api_key,
            base_url=base_url,
            temperature=0.0,  # Deterministic for evaluation
            n=1,  # DeepSeek only supports n=1
        )

        # Wrap with RAGAS LangchainLLMWrapper and store it
        from ragas.llms import LangchainLLMWrapper
        self.ragas_llm = LangchainLLMWrapper(langchain_llm)

        # Configure embeddings
        self._configure_embeddings()

        logger.info(f"RAGAS LLM configured: {model} at {base_url}")

    def _configure_embeddings(self) -> None:
        """
        Configure embeddings for RAGAS metrics that need them.

        Uses unified embedding service abstraction for SiliconFlow BAAI/bge-m3 model.
        """
        from src.config.settings import settings
        from src.embedding.utils import create_embedding_from_settings
        from ragas.embeddings import LangchainEmbeddingsWrapper

        try:
            # Create embedding service using our unified abstraction
            embedding_service = create_embedding_from_settings()
            
            # Create Langchain-compatible wrapper
            class EmbeddingWrapper:
                def __init__(self, service):
                    self.service = service
                
                def embed_documents(self, texts: List[str]) -> List[List[float]]:
                    return self.service.encode(texts)
                
                def embed_query(self, text: str) -> List[float]:
                    return self.service.encode_single(text)
            
            embeddings = EmbeddingWrapper(embedding_service)
            self.ragas_embeddings = LangchainEmbeddingsWrapper(embeddings)

            logger.info(f"RAGAS embeddings configured with SiliconFlow BAAI/bge-m3 model")

        except ImportError:
            logger.warning(
                "RAGAS dependencies not installed. "
                "Install with: pip install ragas"
            )
            logger.warning("context_precision, context_recall, and answer_relevancy metrics may fail")

    def evaluate_sample(self, result: RAGResult, sample: RagSample) -> Dict[str, float]:
        """
        Evaluate a single sample.

        Args:
            result: RAG pipeline result
            sample: Ground truth sample

        Returns:
            Dictionary of metric scores
        """
        # Convert to RAGAS format
        evaluation_data = {
            "question": [result.question],
            "answer": [result.answer],
            "contexts": [[doc.content for doc in result.retrieved_docs]],
            "ground_truth": [sample.reference_answer],
        }

        dataset = Dataset.from_dict(evaluation_data)

        # Select metrics
        ragas_metrics = [
            self.metric_map[m] for m in self.metrics if m in self.metric_map
        ]

        # Run evaluation
        try:
            # Pass llm and embeddings directly to evaluate to prevent OpenAI API usage
            scores = evaluate(
                dataset,
                metrics=ragas_metrics,
                llm=self.ragas_llm,
                embeddings=self.ragas_embeddings,
            )

            # Extract scores from EvaluationResult
            result_metrics = {}
            for score_item in scores.scores:
                for metric_name in self.metrics:
                    if metric_name in score_item:
                        value = score_item[metric_name]
                        result_metrics[metric_name] = float(value) if value is not None else 0.0

            return result_metrics

        except Exception as e:
            logger.error(f"RAGAS evaluation failed: {e}")
            return {metric: 0.0 for metric in self.metrics}

    def evaluate_batch(
        self, results: List[RAGResult], samples: List[RagSample]
    ) -> Dict:
        """
        Evaluate a batch of samples.

        Args:
            results: List of RAG results
            samples: List of ground truth samples

        Returns:
            Dictionary with metric scores and statistics
        """
        if len(results) != len(samples):
            raise ValueError("Results and samples must have same length")

        # Prepare data
        data = {
            "question": [r.question for r in results],
            "answer": [r.answer for r in results],
            "contexts": [[doc.content for doc in r.retrieved_docs] for r in results],
            "ground_truth": [s.reference_answer for s in samples],
        }

        dataset = Dataset.from_dict(data)

        # Select metrics
        ragas_metrics = [
            self.metric_map[m] for m in self.metrics if m in self.metric_map
        ]

        logger.info(f"RAGAS metrics selected: {[(m, type(m).__name__) for m in ragas_metrics]}")

        # Run evaluation
        try:
            import traceback
            logger.info("Calling RAGAS evaluate function...")
            # Pass llm and embeddings directly to evaluate to prevent OpenAI API usage
            scores = evaluate(
                dataset,
                metrics=ragas_metrics,
                llm=self.ragas_llm,
                embeddings=self.ragas_embeddings,
            )
            logger.info(f"RAGAS evaluate completed. Score type: {type(scores)}")

            # Extract scores from EvaluationResult.scores
            all_scores = scores.scores  # List of dicts with metric scores

            # Compute statistics from the scores list
            summary = {}

            # Collect scores per metric
            metric_values = {metric: [] for metric in self.metrics}
            for score_item in all_scores:
                for metric_name in self.metrics:
                    if metric_name in score_item:
                        value = score_item[metric_name]
                        if value is not None:
                            metric_values[metric_name].append(float(value))

            # Calculate statistics
            for metric_name, values in metric_values.items():
                if values:
                    summary[metric_name] = {
                        "mean": float(sum(values) / len(values)),
                        "min": float(min(values)),
                        "max": float(max(values)),
                        "count": len(values),
                    }

            return {
                "metrics": summary,
                "raw_scores": all_scores,
            }

        except Exception as e:
            logger.error(f"RAGAS batch evaluation failed: {e}")
            logger.error(f"Error type: {type(e).__name__}")
            logger.error(f"Traceback:\n{traceback.format_exc()}")
            raise
