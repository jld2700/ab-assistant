"""
Convert CMRC2018 dataset to RAG evaluation format.

CMRC2018 -> RAG Format mapping:
- context -> RAG document chunk
- question -> RAG query
- answers['text'] -> RAG reference answer
"""

from typing import List, Dict, Any
from pydantic import BaseModel, Field
from loguru import logger
from pathlib import Path
import json
import re


class RagSample(BaseModel):
    """RAG evaluation sample."""

    sample_id: str = Field(description="Unique sample identifier")
    question: str = Field(description="User question")
    reference_answer: str = Field(description="Ground truth answer")
    contexts: List[str] = Field(default_factory=list, description="Relevant context passages")
    document_id: str = Field(description="Source document ID")
    metadata: Dict[str, Any] = Field(default_factory=dict, description="Additional metadata")


class CMRC2018ToRAGConverter:
    """Convert CMRC2018 dataset to RAG evaluation format."""

    def __init__(
        self,
        chunk_size: int = 500,
        chunk_overlap: int = 50,
        include_context_only: bool = True,
    ):
        """
        Initialize converter.

        Args:
            chunk_size: Maximum size of context chunks
            chunk_overlap: Overlap between chunks
            include_context_only: If True, include the original context as a chunk
        """
        self.chunk_size = chunk_size
        self.chunk_overlap = chunk_overlap
        self.include_context_only = include_context_only

    def convert_sample(
        self,
        cmrc_sample: Dict[str, Any],
        document_id: str | None = None,
    ) -> RagSample:
        """
        Convert a single CMRC2018 sample to RAG format.

        Args:
            cmrc_sample: CMRC2018 sample with context, question, answers
            document_id: Optional document ID (defaults to cmrc_sample['id'])

        Returns:
            RagSample in RAG evaluation format
        """
        doc_id = document_id or cmrc_sample.get("id", "unknown")

        # Extract answer text (first answer if multiple)
        answers = cmrc_sample.get("answers", {})
        answer_texts = answers.get("text", [])
        reference_answer = answer_texts[0] if answer_texts else ""

        # Extract context
        context = cmrc_sample.get("context", "")
        contexts = self._chunk_context(context) if context else []

        return RagSample(
            sample_id=cmrc_sample.get("id", "unknown"),
            question=cmrc_sample.get("question", ""),
            reference_answer=reference_answer,
            contexts=contexts,
            document_id=doc_id,
            metadata={
                "original_answer_start": answers.get("answer_start", []),
                "original_context_length": len(context),
                "num_chunks": len(contexts),
            },
        )

    def convert_dataset(self, cmrc_dataset: List[Dict[str, Any]]) -> List[RagSample]:
        """
        Convert entire CMRC2018 dataset to RAG format.

        Args:
            cmrc_dataset: List of CMRC2018 samples

        Returns:
            List of RagSample objects
        """
        logger.info(f"Converting {len(cmrc_dataset)} samples to RAG format...")

        rag_samples = []
        for i, sample in enumerate(cmrc_dataset):
            try:
                rag_sample = self.convert_sample(sample, document_id=f"doc-{i}")
                rag_samples.append(rag_sample)
            except Exception as e:
                logger.warning(f"Failed to convert sample {i}: {e}")

        logger.info(f"Converted {len(rag_samples)} samples successfully")
        return rag_samples

    def _chunk_context(self, context: str) -> List[str]:
        """
        Split context into chunks.

        Args:
            context: Full context text

        Returns:
            List of context chunks
        """
        if len(context) <= self.chunk_size:
            return [context] if self.include_context_only else []

        chunks = []
        start = 0

        while start < len(context):
            end = start + self.chunk_size
            chunk = context[start:end]

            # Try to break at sentence boundary
            if end < len(context):
                last_period = chunk.rfind("。")
                last_question = chunk.rfind("？")
                last_exclamation = chunk.rfind("！")
                last_delimiter = max(last_period, last_question, last_exclamation)

                if last_delimiter > self.chunk_size // 2:
                    chunk = context[start : start + last_delimiter + 1]
                    end = start + last_delimiter + 1

            chunks.append(chunk)
            start = end - self.chunk_overlap

        return chunks

    def save_rag_dataset(self, rag_samples: List[RagSample], output_path: str):
        """
        Save converted RAG dataset to JSON file.

        Args:
            rag_samples: List of RagSample objects
            output_path: Output file path
        """
        output_path = Path(output_path)
        output_path.parent.mkdir(parents=True, exist_ok=True)

        data = [sample.model_dump() for sample in rag_samples]

        with open(output_path, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)

        logger.info(f"Saved {len(rag_samples)} samples to {output_path}")

    def load_rag_dataset(self, input_path: str) -> List[RagSample]:
        """
        Load RAG dataset from JSON file.

        Args:
            input_path: Input file path

        Returns:
            List of RagSample objects
        """
        with open(input_path, "r", encoding="utf-8") as f:
            data = json.load(f)

        return [RagSample(**sample) for sample in data]
