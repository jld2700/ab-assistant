"""RAG pipeline combining retrieval and generation."""

import time
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
from loguru import logger

from src.rag.retriever import DocumentRetriever, RetrievalResult
from src.rag.generator import AnswerGenerator


class RAGResult(BaseModel):
    """Result from RAG pipeline."""

    question: str = Field(description="Input question")
    answer: str = Field(description="Generated answer")
    retrieved_docs: List[RetrievalResult] = Field(description="Retrieved documents")
    retrieval_time_ms: float = Field(description="Retrieval time in milliseconds")
    generation_time_ms: float = Field(description="Generation time in milliseconds")
    error: Optional[str] = Field(default=None, description="Error message if failed")

    @property
    def total_time_ms(self) -> float:
        """Total processing time."""
        return self.retrieval_time_ms + self.generation_time_ms


class RAGPipeline:
    """RAG pipeline for question answering."""

    def __init__(
        self,
        retriever: DocumentRetriever,
        generator: AnswerGenerator,
    ):
        """
        Initialize RAG pipeline.

        Args:
            retriever: Document retriever
            generator: Answer generator
        """
        self.retriever = retriever
        self.generator = generator

    def run(self, question: str, filters: Optional[Dict[str, Any]] = None) -> RAGResult:
        """
        Run RAG pipeline for a question.

        Args:
            question: User question
            filters: Optional metadata filters for retrieval

        Returns:
            RAGResult with answer and metadata
        """
        try:
            # Retrieval
            start_time = time.time()
            retrieved_docs = self.retriever.retrieve(question, filters)
            retrieval_time = (time.time() - start_time) * 1000

            if not retrieved_docs:
                logger.warning(f"No documents retrieved for: {question}")
                return RAGResult(
                    question=question,
                    answer="抱歉，没有找到相关信息。",
                    retrieved_docs=[],
                    retrieval_time_ms=retrieval_time,
                    generation_time_ms=0,
                )

            # Generation
            start_time = time.time()
            answer = self.generator.generate_with_retrieval_results(question, retrieved_docs)
            generation_time = (time.time() - start_time) * 1000

            return RAGResult(
                question=question,
                answer=answer,
                retrieved_docs=retrieved_docs,
                retrieval_time_ms=retrieval_time,
                generation_time_ms=generation_time,
            )

        except Exception as e:
            logger.error(f"RAG pipeline error: {e}")
            raise

    def run_batch(
        self, questions: List[str], filters: Optional[Dict[str, Any]] = None
    ) -> List[RAGResult]:
        """
        Run RAG pipeline for multiple questions.

        Args:
            questions: List of questions
            filters: Optional metadata filters

        Returns:
            List of RAGResult objects
        """
        results = []
        for question in questions:
            result = self.run(question, filters)
            results.append(result)

        return results
