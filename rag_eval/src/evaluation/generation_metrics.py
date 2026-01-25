"""Generation quality metrics for RAG evaluation."""

from typing import Dict, List
from loguru import logger
import re

try:
    from nltk.translate.bleu_score import sentence_bleu, SmoothingFunction
    NLTK_AVAILABLE = True
except ImportError:
    NLTK_AVAILABLE = False
    logger.warning("NLTK not available. Install with: pip install nltk")

try:
    from rouge_score import rouge_scorer
    ROUGE_AVAILABLE = True
except ImportError:
    ROUGE_AVAILABLE = False
    logger.warning("rouge-score not available. Install with: pip install rouge-score")


class GenerationMetricsCalculator:
    """Calculate generation quality metrics."""

    def __init__(self):
        """Initialize calculator."""
        if NLTK_AVAILABLE:
            try:
                import nltk
                nltk.download("punkt", quiet=True)
            except:
                pass

        if ROUGE_AVAILABLE:
            self.rouge_scorer = rouge_scorer.RougeScorer(
                ["rouge1", "rouge2", "rougeL"], use_stemmer=True
            )

    def calculate_all(self, generated: str, reference: str) -> Dict[str, float]:
        """
        Calculate all generation metrics.

        Args:
            generated: Generated answer
            reference: Reference answer

        Returns:
            Dictionary of metric scores
        """
        return {
            "exact_match": self.exact_match(generated, reference),
            "f1": self.f1_score(generated, reference),
            "bleu": self.bleu(generated, reference),
            "rouge1": self.rouge(generated, reference, "rouge1"),
            "rouge2": self.rouge(generated, reference, "rouge2"),
            "rougeL": self.rouge(generated, reference, "rougeL"),
        }

    def exact_match(self, generated: str, reference: str) -> float:
        """Calculate exact match score."""
        gen_norm = self._normalize(generated)
        ref_norm = self._normalize(reference)
        return 1.0 if gen_norm == ref_norm else 0.0

    def f1_score(self, generated: str, reference: str) -> float:
        """Calculate token-level F1 score."""
        gen_tokens = set(self._tokenize(generated))
        ref_tokens = set(self._tokenize(reference))

        if not gen_tokens and not ref_tokens:
            return 1.0
        if not gen_tokens or not ref_tokens:
            return 0.0

        common = gen_tokens & ref_tokens

        precision = len(common) / len(gen_tokens)
        recall = len(common) / len(ref_tokens)

        if precision + recall == 0:
            return 0.0

        f1 = 2 * precision * recall / (precision + recall)
        return f1

    def bleu(self, generated: str, reference: str) -> float:
        """Calculate BLEU score."""
        if not NLTK_AVAILABLE:
            return 0.0

        try:
            # Handle empty inputs
            if not generated or not reference:
                return 0.0

            # Character-level tokenization for Chinese
            ref_tokens = list(reference)
            gen_tokens = list(generated)

            if not gen_tokens or not ref_tokens:
                return 0.0

            smoothing = SmoothingFunction().method1
            score = sentence_bleu([ref_tokens], gen_tokens, smoothing_function=smoothing)
            return float(score)

        except Exception as e:
            logger.warning(f"BLEU calculation failed: {e}")
            return 0.0

    def rouge(self, generated: str, reference: str, rouge_type: str = "rouge1") -> float:
        """Calculate ROUGE score."""
        if not ROUGE_AVAILABLE:
            return 0.0

        try:
            scores = self.rouge_scorer.score(reference, generated)
            return scores[rouge_type].fmeasure

        except Exception as e:
            logger.warning(f"ROUGE calculation failed: {e}")
            return 0.0

    def _normalize(self, text: str) -> str:
        """Normalize text for comparison."""
        text = re.sub(r"\s+", " ", text)
        return text.strip().lower()

    def _tokenize(self, text: str) -> List[str]:
        """Character-level tokenization for Chinese text."""
        return list(self._normalize(text))

    def calculate_batch(
        self, generated_list: List[str], reference_list: List[str]
    ) -> Dict[str, float]:
        """
        Calculate average metrics for a batch.

        Args:
            generated_list: List of generated answers
            reference_list: List of reference answers

        Returns:
            Dictionary of average metric scores
        """
        if len(generated_list) != len(reference_list):
            raise ValueError("Generated and reference lists must have same length")

        if not generated_list:
            return {
                "exact_match": 0.0,
                "f1": 0.0,
                "bleu": 0.0,
                "rouge1": 0.0,
                "rouge2": 0.0,
                "rougeL": 0.0,
            }

        all_metrics = []
        for gen, ref in zip(generated_list, reference_list):
            metrics = self.calculate_all(gen, ref)
            all_metrics.append(metrics)

        # Calculate averages
        averages = {}
        for key in all_metrics[0].keys():
            values = [m[key] for m in all_metrics]
            averages[key] = sum(values) / len(values)

        return averages
