#!/usr/bin/env python3
"""
RAG Evaluation System - Main Entry Point

Usage:
    python run_evaluation.py --dataset data/processed/rag_dataset.json
    python run_evaluation.py --quick-test
"""

import argparse
import sys
import time
from pathlib import Path
from loguru import logger
import json

# Add src to path
sys.path.insert(0, str(Path(__file__).parent / "src"))

from src.config.settings import settings
from src.dataset.rag_converter import CMRC2018ToRAGConverter, RagSample
from src.vector_store import create_vector_store
from src.rag.retriever import DocumentRetriever
from src.rag.generator import AnswerGenerator
from src.rag.pipeline import RAGPipeline
from src.evaluation.runner import EvaluationRunner


def load_samples(dataset_path: str) -> list[RagSample]:
    """Load RAG samples from file."""
    converter = CMRC2018ToRAGConverter()
    return converter.load_rag_dataset(dataset_path)


def run_evaluation(
    samples: list[RagSample],
    top_k: int = 5,
    output_dir: str = "reports",
    embedding_model: str = None,
) -> dict:
    """
    Run full evaluation on samples.

    Args:
        samples: List of RAG samples
        top_k: Number of documents to retrieve
        output_dir: Output directory for reports
        embedding_model: Embedding model name

    Returns:
        Evaluation results dictionary
    """
    if embedding_model is None:
        embedding_model = settings.embedding_model

    logger.info(f"Starting evaluation on {len(samples)} samples with embedding: {embedding_model}...")

    # Initialize components
    # Note: vector_store uses unified embedding service (settings.embedding_model)
    # The embedding_model parameter here is only for RAGAS evaluation
    vector_store = create_vector_store(
        collection_name="evaluation"
    )
    retriever = DocumentRetriever(vector_store=vector_store, top_k=top_k)
    generator = AnswerGenerator()
    pipeline = RAGPipeline(retriever=retriever, generator=generator)

    # Run evaluation
    runner = EvaluationRunner(
        pipeline=pipeline,
        vector_store=vector_store,
        output_dir=output_dir,
        use_ragas=True,  # Enable RAGAS metrics if available
        embedding_model=embedding_model,
        ragas_llm_model=settings.deepseek_model,
        ragas_llm_api_key=settings.deepseek_api_key,
    )
    report = runner.run(samples, top_k=top_k)

    return report


def main():
    parser = argparse.ArgumentParser(description="RAG Evaluation System")
    parser.add_argument(
        "--dataset-path", type=str, default="data/processed/rag_dataset.json",
        help="Path to RAG dataset JSON file"
    )
    parser.add_argument("--output-dir", type=str, default="reports", help="Output directory")
    parser.add_argument("--top-k", type=int, default=5, help="Number of documents to retrieve")
    parser.add_argument("--quick-test", action="store_true", help="Run on 5 samples only")
    parser.add_argument("--verbose", "-v", action="store_true", help="Verbose output")

    args = parser.parse_args()

    if args.verbose:
        logger.remove()
        logger.add(sys.stderr, level="DEBUG")

    logger.info("RAG Evaluation System starting...")

    # Load samples
    samples = load_samples(args.dataset_path)

    if args.quick_test:
        samples = samples[:5]
        logger.info(f"Quick test mode: using {len(samples)} samples")

    # Run evaluation
    results = run_evaluation(samples, top_k=args.top_k, output_dir=args.output_dir)

    # Print summary
    logger.info("=" * 60)
    logger.info("EVALUATION SUMMARY")
    logger.info("=" * 60)
    logger.info(f"Samples: {results['num_samples']}")

    # Retrieval metrics
    logger.info("\n📊 Retrieval Metrics:")
    logger.info(f"  MRR: {results['metrics']['retrieval']['mrr']:.3f}")
    logger.info(f"  NDCG: {results['metrics']['retrieval']['ndcg']:.3f}")
    logger.info(f"  MAP: {results['metrics']['retrieval']['map']:.3f}")

    # Generation metrics
    logger.info("\n✍️ Generation Metrics:")
    logger.info(f"  F1: {results['metrics']['generation']['f1']:.3f}")
    logger.info(f"  BLEU: {results['metrics']['generation']['bleu']:.3f}")
    logger.info(f"  ROUGE-L: {results['metrics']['generation']['rougeL']:.3f}")

    # RAGAS metrics (if available)
    if "ragas" in results['metrics'] and results['metrics']['ragas']:
        logger.info("\n🎯 RAGAS Metrics:")
        ragas = results['metrics']['ragas']
        ragas_names = {
            "faithfulness": "忠信度",
            "answer_relevancy": "答案相关度",
            "context_precision": "上下文精确度",
            "context_recall": "上下文召回度",
        }
        for key, value in ragas.items():
            name = ragas_names.get(key, key)
            if isinstance(value, dict) and "mean" in value:
                logger.info(f"  {name}: {value['mean']:.3f}")
            elif isinstance(value, (int, float)):
                logger.info(f"  {name}: {float(value):.3f}")

    # Performance metrics
    if "total" in results["metrics"]["performance"]:
        logger.info(f"\n⚡ Performance:")
        logger.info(f"  Avg Total Time: {results['metrics']['performance']['total']['avg_ms']:.1f}ms")

    logger.info("=" * 60)


if __name__ == "__main__":
    main()
