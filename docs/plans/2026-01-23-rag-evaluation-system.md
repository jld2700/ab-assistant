# RAG Evaluation System Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build a Python-based offline RAG evaluation system using CMRC2018 dataset and RAGAS framework.

**Architecture:** Independent Python module with dataset conversion, configurable RAG pipeline (retriever + generator), vector storage (Chroma/FAISS), and comprehensive metrics (RAGAS + custom retrieval/generation/performance metrics).

**Tech Stack:** Python 3.10+, RAGAS, LangChain, Chroma/FAISS, HuggingFace Datasets, Sentence Transformers

---

## Task 1: Project Skeleton & Configuration

**Files:**
- Create: `rag-evaluation/pyproject.toml`
- Create: `rag-evaluation/requirements.txt`
- Create: `rag-evaluation/.gitignore`
- Create: `rag-evaluation/src/config/settings.py`
- Create: `rag-evaluation/src/config/prompts.py`
- Create: `rag-evaluation/src/__init__.py`
- Create: `rag-evaluation/run_evaluation.py`

**Step 1: Create project root structure**

Run:
```bash
cd /Users/didi/code/rag-evaluation
mkdir -p data/{raw,processed,vectors} src/{dataset,rag,evaluation,vector_store,config} tests reports
touch src/__init__.py
```

**Step 2: Create pyproject.toml**

```toml
[project]
name = "rag-evaluation"
version = "0.1.0"
description = "RAG Evaluation System using CMRC2018 and RAGAS"
requires-python = ">=3.10"
dependencies = [
    "ragas>=0.1.0",
    "langchain>=0.1.0",
    "langchain-openai>=0.0.5",
    "chromadb>=0.4.0",
    "faiss-cpu>=1.7.0",
    "datasets>=2.14.0",
    "pandas>=2.0.0",
    "numpy>=1.24.0",
    "sentence-transformers>=2.2.0",
    "nltk>=3.8.0",
    "scikit-learn>=1.3.0",
    "pydantic>=2.0.0",
    "pydantic-settings>=2.0.0",
    "loguru>=0.7.0",
    "python-dotenv>=1.0.0",
]

[project.optional-dependencies]
dev = [
    "pytest>=7.4.0",
    "pytest-cov>=4.1.0",
    "black>=23.0.0",
    "ruff>=0.1.0",
]

[build-system]
requires = ["hatchling"]
build-backend = "hatchling.build"

[tool.ruff]
line-length = 100
target-version = "py310"

[tool.black]
line-length = 100
target-version = ['py310']
```

**Step 3: Create requirements.txt (for pip compatibility)**

```txt
ragas>=0.1.0
langchain>=0.1.0
langchain-openai>=0.0.5
chromadb>=0.4.0
faiss-cpu>=1.7.0
datasets>=2.14.0
pandas>=2.0.0
numpy>=1.24.0
sentence-transformers>=2.2.0
nltk>=3.8.0
scikit-learn>=1.3.0
pydantic>=2.0.0
pydantic-settings>=2.0.0
loguru>=0.7.0
python-dotenv>=1.0.0

# Dev dependencies
pytest>=7.4.0
pytest-cov>=4.1.0
black>=23.0.0
ruff>=0.1.0
```

**Step 4: Create .gitignore**

```
# Python
__pycache__/
*.py[cod]
*$py.class
*.so
.Python
build/
develop-eggs/
dist/
downloads/
eggs/
.eggs/
lib/
lib64/
parts/
sdist/
var/
wheels/
*.egg-info/
.installed.cfg
*.egg

# Virtual environments
venv/
ENV/
env/
.venv

# IDEs
.vscode/
.idea/
*.swp
*.swo

# Project specific
data/raw/*
!data/raw/.gitkeep
data/processed/*
!data/processed/.gitkeep
data/vectors/*
!data/vectors/.gitkeep
reports/*
!reports/.gitkeep

# Environment
.env
.env.local

# Jupyter
.ipynb_checkpoints/
*.ipynb

# Logs
*.log
logs/
```

**Step 5: Create configuration module**

`src/config/settings.py`:

```python
from pydantic_settings import BaseSettings
from pydantic import Field
from typing import Literal


class Settings(BaseSettings):
    """Application settings."""

    # LLM Configuration
    openai_api_key: str = Field(default="", description="OpenAI API key")
    openai_base_url: str = Field(default="https://api.openai.com/v1", description="OpenAI base URL")
    llm_model: str = Field(default="gpt-3.5-turbo", description="LLM model name")
    llm_temperature: float = Field(default=0.7, description="LLM temperature")

    # Embedding Configuration
    embedding_model: str = Field(
        default="sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2",
        description="Embedding model name (HuggingFace)"
    )
    embedding_device: str = Field(default="cpu", description="Embedding computation device")

    # Vector Store Configuration
    vector_store_type: Literal["chroma", "faiss"] = Field(
        default="chroma", description="Vector store backend"
    )
    chroma_persist_directory: str = Field(
        default="data/vectors/chroma", description="Chroma persist directory"
    )
    faiss_index_path: str = Field(default="data/vectors/faiss.index", description="FAISS index path")

    # Retrieval Configuration
    retrieval_top_k: int = Field(default=5, description="Number of documents to retrieve")
    retrieval_threshold: float = Field(default=0.0, description="Minimum similarity threshold")

    # Evaluation Configuration
    dataset_path: str = Field(default="data/raw/cmrc2018", description="Dataset directory")
    processed_data_path: str = Field(
        default="data/processed/rag_dataset.json", description="Processed dataset path"
    )
    test_split_size: float = Field(default=0.2, description="Test set split ratio")
    batch_size: int = Field(default=10, description="Evaluation batch size")

    # Report Configuration
    report_output_dir: str = Field(default="reports", description="Report output directory")

    class Config:
        env_file = ".env"
        env_file_encoding = "utf-8"


# Global settings instance
settings = Settings()
```

**Step 6: Create prompts module**

`src/config/prompts.py`:

```python
RAG_GENERATION_PROMPT = """你是一个专业的问答助手。请根据以下上下文信息回答用户的问题。

上下文信息：
{context}

问题：{question}

请基于上述上下文提供准确、简洁的答案。如果上下文中没有足够的信息来回答问题，请明确说明。
"""

RAG_GENERATION_PROMPT_EN = """You are a professional Q&A assistant. Please answer the user's question based on the following context information.

Context:
{context}

Question: {question}

Please provide an accurate and concise answer based on the context above. If there is not enough information in the context to answer the question, please state clearly."""
```

**Step 7: Create main entry point**

`run_evaluation.py`:

```python
#!/usr/bin/env python3
"""
RAG Evaluation System - Main Entry Point

Usage:
    python run_evaluation.py --config config.yaml
    python run_evaluation.py --quick-test
"""

import argparse
import sys
from loguru import logger
from pathlib import Path

# Add src to path
sys.path.insert(0, str(Path(__file__).parent / "src"))


def main():
    parser = argparse.ArgumentParser(description="RAG Evaluation System")
    parser.add_argument(
        "--quick-test", action="store_true", help="Run a quick test with sample data"
    )
    parser.add_argument("--dataset-path", type=str, help="Path to CMRC2018 dataset")
    parser.add_argument("--output-dir", type=str, default="reports", help="Output directory")
    parser.add_argument("--top-k", type=int, default=5, help="Number of documents to retrieve")
    parser.add_argument("--verbose", "-v", action="store_true", help="Verbose output")

    args = parser.parse_args()

    logger.info("RAG Evaluation System starting...")

    # TODO: Implement evaluation pipeline
    logger.info("Evaluation complete!")


if __name__ == "__main__":
    main()
```

**Step 8: Create placeholder files**

```bash
touch data/raw/.gitkeep data/processed/.gitkeep data/vectors/.gitkeep reports/.gitkeep
touch src/dataset/__init__.py src/rag/__init__.py src/evaluation/__init__.py src/vector_store/__init__.py
touch tests/__init__.py tests/test_dataset.py tests/test_rag.py tests/test_evaluation.py
```

**Step 9: Initialize environment**

Run:
```bash
cd /Users/didi/code/rag-evaluation
python -m venv .venv
source .venv/bin/activate
pip install --upgrade pip
pip install -e .
```

**Step 10: Verify setup**

Run:
```bash
python run_evaluation.py --help
```

Expected: Help message showing all options

**Step 11: Commit**

```bash
git add -A
git commit -m "feat: initialize RAG evaluation project structure and configuration"
```

---

## Task 2: Dataset Module - CMRC2018 Loader

**Files:**
- Create: `src/dataset/cmrc2018_loader.py`
- Test: `tests/test_dataset.py`

**Step 1: Write failing test for CMRC2018 loader**

`tests/test_dataset.py`:

```python
import pytest
from pathlib import Path
from src.dataset.cmrc2018_loader import CMRC2018Loader


def test_cmrc2018_loader_init():
    """Test loader initialization."""
    loader = CMRC2018Loader(data_path="data/raw")
    assert loader.data_path == "data/raw"


@pytest.mark.skipif(not Path("data/raw").exists(), reason="Data not downloaded")
def test_load_cmrc2018():
    """Test loading CMRC2018 dataset."""
    loader = CMRC2018Loader(data_path="data/raw")
    data = loader.load()

    assert "train" in data or "validation" in data
    assert len(data) > 0


@pytest.mark.skipif(not Path("data/raw").exists(), reason="Data not downloaded")
def test_cmrc2018_sample_structure():
    """Test CMRC2018 sample has required fields."""
    loader = CMRC2018Loader(data_path="data/raw")
    data = loader.load()

    # Get first sample from train or validation
    split = "train" if "train" in data else "validation"
    sample = data[split][0]

    assert "context" in sample
    assert "question" in sample
    assert "answers" in sample
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_dataset.py -v
```

Expected: FAIL with "ModuleNotFoundError: No module named 'src.dataset.cmrc2018_loader'"

**Step 3: Implement CMRC2018 loader**

`src/dataset/cmrc2018_loader.py`:

```python
"""
CMRC2018 Dataset Loader

CMRC2018 is a Chinese machine reading comprehension dataset.
Format: https://arxiv.org/abs/1810.07947

Each sample contains:
- context: The passage text
- question: Question about the passage
- answers: Dictionary with 'text' (list of answer strings) and 'answer_start' (list of start positions)
- id: Unique identifier
"""

from datasets import load_dataset, DatasetDict
from loguru import logger
from pathlib import Path
from typing import Optional, Dict, Any


class CMRC2018Loader:
    """Loader for CMRC2018 dataset."""

    def __init__(
        self,
        data_path: Optional[str] = None,
        use_huggingface: bool = True,
        cache_dir: Optional[str] = None,
    ):
        """
        Initialize CMRC2018 loader.

        Args:
            data_path: Local path to CMRC2018 data (if not using HuggingFace)
            use_huggingface: If True, load from HuggingFace hub
            cache_dir: Cache directory for HuggingFace datasets
        """
        self.data_path = data_path or "data/raw"
        self.use_huggingface = use_huggingface
        self.cache_dir = cache_dir

    def load(self) -> DatasetDict:
        """
        Load CMRC2018 dataset.

        Returns:
            DatasetDict with 'train' and 'validation' splits
        """
        if self.use_huggingface:
            logger.info("Loading CMRC2018 from HuggingFace hub...")
            dataset = load_dataset(
                "cmrc2018", cache_dir=self.cache_dir, trust_remote_code=True
            )
            logger.info(f"Loaded CMRC2018: {len(dataset['train'])} train, {len(dataset['validation'])} val")
            return dataset
        else:
            logger.info(f"Loading CMRC2018 from local path: {self.data_path}")
            # Load from local files (JSON/JSONL format)
            return self._load_from_local()

    def _load_from_local(self) -> DatasetDict:
        """Load CMRC2018 from local files."""
        from datasets import Dataset
        import json

        data_path = Path(self.data_path)
        splits = {}

        for split in ["train", "validation", "test"]:
            split_file = data_path / f"{split}.json"
            if split_file.exists():
                with open(split_file, "r", encoding="utf-8") as f:
                    data = json.load(f)
                    splits[split] = Dataset.from_list(data)

        if not splits:
            raise FileNotFoundError(f"No CMRC2018 data found in {self.data_path}")

        return DatasetDict(splits)

    def get_sample(self, split: str = "validation", index: int = 0) -> Dict[str, Any]:
        """
        Get a single sample from the dataset.

        Args:
            split: Dataset split ('train', 'validation', 'test')
            index: Sample index

        Returns:
            Dictionary containing context, question, answers
        """
        dataset = self.load()
        return dataset[split][index]

    def get_statistics(self) -> Dict[str, Any]:
        """
        Get dataset statistics.

        Returns:
            Dictionary with dataset statistics
        """
        dataset = self.load()
        stats = {}

        for split_name, split_data in dataset.items():
            stats[split_name] = {
                "num_samples": len(split_data),
                "avg_context_length": sum(len(s["context"]) for s in split_data) / len(split_data),
                "avg_question_length": sum(len(s["question"]) for s in split_data)
                / len(split_data),
            }

        return stats
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_dataset.py -v
```

Expected: PASS

**Step 5: Add download utility**

`src/dataset/cmrc2018_loader.py` (add to class):

```python
    @staticmethod
    def download(data_path: str = "data/raw/cmrc2018"):
        """
        Download CMRC2018 dataset from HuggingFace.

        Args:
            data_path: Directory to save the dataset
        """
        from datasets import load_dataset

        logger.info(f"Downloading CMRC2018 to {data_path}...")
        dataset = load_dataset("cmrc2018", trust_remote_code=True)

        # Save to disk
        dataset.save_to_disk(data_path)
        logger.info(f"CMRC2018 downloaded to {data_path}")
```

**Step 6: Commit**

```bash
git add src/dataset tests/test_dataset.py
git commit -m "feat: implement CMRC2018 dataset loader"
```

---

## Task 3: Dataset Module - RAG Format Converter

**Files:**
- Create: `src/dataset/rag_converter.py`
- Test: `tests/test_dataset.py` (add tests)

**Step 1: Write failing test for RAG converter**

`tests/test_dataset.py` (add):

```python
from src.dataset.rag_converter import CMRC2018ToRAGConverter, RagSample


def test_rag_converter_init():
    """Test RAG converter initialization."""
    converter = CMRC2018ToRAGConverter()
    assert converter is not None


def test_convert_single_sample():
    """Test converting a single CMRC2018 sample to RAG format."""
    # Mock CMRC2018 sample
    cmrc_sample = {
        "id": "test-001",
        "context": "这是一段测试文本。",
        "question": "这是什么？",
        "answers": {"text": ["测试文本"], "answer_start": [4]},
    }

    converter = CMRC2018ToRAGConverter()
    rag_sample = converter.convert_sample(cmrc_sample, document_id="doc-001")

    assert isinstance(rag_sample, RagSample)
    assert rag_sample.sample_id == "test-001"
    assert rag_sample.question == "这是什么？"
    assert rag_sample.reference_answer == "测试文本"
    assert len(rag_sample.contexts) == 1
    assert rag_sample.document_id == "doc-001"


def test_convert_dataset():
    """Test converting entire dataset."""
    mock_dataset = [
        {
            "id": "test-001",
            "context": "文本A",
            "question": "问题A",
            "answers": {"text": ["答案A"], "answer_start": [0]},
        },
        {
            "id": "test-002",
            "context": "文本B",
            "question": "问题B",
            "answers": {"text": ["答案B"], "answer_start": [0]},
        },
    ]

    converter = CMRC2018ToRAGConverter()
    rag_samples = converter.convert_dataset(mock_dataset)

    assert len(rag_samples) == 2
    assert all(isinstance(s, RagSample) for s in rag_samples)


def test_rag_sample_model():
    """Test RagSample pydantic model."""
    sample = RagSample(
        sample_id="test-001",
        question="测试问题",
        reference_answer="测试答案",
        contexts=["上下文1", "上下文2"],
        document_id="doc-001",
    )

    assert sample.sample_id == "test-001"
    assert len(sample.contexts) == 2
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_dataset.py::test_convert_single_sample -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement RAG converter**

`src/dataset/rag_converter.py`:

```python
"""
Convert CMRC2018 dataset to RAG evaluation format.

CMRC2018 -> RAG Format mapping:
- context -> RAG document chunk
- question -> RAG query
- answers['text'] -> RAG reference answer
"""

from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
from loguru import logger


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
        document_id: Optional[str] = None,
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
        import json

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
        import json

        with open(input_path, "r", encoding="utf-8") as f:
            data = json.load(f)

        return [RagSample(**sample) for sample in data]
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_dataset.py -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/dataset/rag_converter.py tests/test_dataset.py
git commit -m "feat: implement CMRC2018 to RAG format converter"
```

---

## Task 4: Dataset Module - Data Splitter

**Files:**
- Create: `src/dataset/splitter.py`
- Test: `tests/test_dataset.py` (add tests)

**Step 1: Write failing test**

`tests/test_dataset.py` (add):

```python
from src.dataset.splitter import DatasetSplitter


def test_splitter_train_test_split():
    """Test basic train/test split."""
    samples = [
        RagSample(sample_id=f"sample-{i}", question=f"q{i}", reference_answer=f"a{i}", contexts=[], document_id=f"doc-{i}")
        for i in range(100)
    ]

    splitter = DatasetSplitter(test_size=0.2, random_seed=42)
    train, test = splitter.split(samples)

    assert len(train) == 80
    assert len(test) == 20
    assert len(train) + len(test) == 100


def test_splitter_stratified():
    """Test stratified split by document_id."""
    samples = []
    for doc_id in ["doc-a", "doc-b", "doc-c"]:
        for i in range(10):
            samples.append(
                RagSample(
                    sample_id=f"{doc_id}-{i}",
                    question=f"q{i}",
                    reference_answer=f"a{i}",
                    contexts=[],
                    document_id=doc_id,
                )
            )

    splitter = DatasetSplitter(test_size=0.3, stratify_by="document_id", random_seed=42)
    train, test = splitter.split(samples)

    # Check distribution
    train_docs = set(s.document_id for s in train)
    test_docs = set(s.document_id for s in test)

    # Stratified split should keep documents together
    assert len(train) == 21  # ~70%
    assert len(test) == 9  # ~30%
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_dataset.py::test_splitter_train_test_split -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement splitter**

`src/dataset/splitter.py`:

```python
"""
Dataset splitting utilities for RAG evaluation.
"""

from typing import List, Tuple, Optional
from sklearn.model_selection import train_test_split
from loguru import logger
import random


class DatasetSplitter:
    """Split RAG dataset into train/validation/test sets."""

    def __init__(
        self,
        test_size: float = 0.2,
        val_size: float = 0.1,
        stratify_by: Optional[str] = None,
        random_seed: int = 42,
    ):
        """
        Initialize splitter.

        Args:
            test_size: Fraction of data for test set
            val_size: Fraction of data for validation set
            stratify_by: Field name to stratify by (e.g., 'document_id')
            random_seed: Random seed for reproducibility
        """
        self.test_size = test_size
        self.val_size = val_size
        self.stratify_by = stratify_by
        self.random_seed = random_seed

    def split(
        self, samples: List
    ) -> Tuple[List, List, Optional[List]]:
        """
        Split dataset into train and test sets.

        Args:
            samples: List of RagSample objects

        Returns:
            Tuple of (train_samples, test_samples) or (train, val, test) if val_size > 0
        """
        if self.stratify_by:
            return self._stratified_split(samples)
        else:
            return self._simple_split(samples)

    def _simple_split(self, samples: List) -> Tuple:
        """Simple random split."""
        if self.val_size > 0:
            # First split: train+val vs test
            train_val, test = train_test_split(
                samples,
                test_size=self.test_size,
                random_state=self.random_seed,
            )
            # Second split: train vs val
            val_ratio = self.val_size / (1 - self.test_size)
            train, val = train_test_split(
                train_val, test_size=val_ratio, random_state=self.random_seed
            )
            return train, val, test
        else:
            train, test = train_test_split(samples, test_size=self.test_size, random_state=self.random_seed)
            return train, test, None

    def _stratified_split(self, samples: List) -> Tuple:
        """Stratified split ensuring groups stay together."""
        # Group by stratify field
        groups = {}
        for sample in samples:
            key = getattr(sample, self.stratify_by, "default")
            if key not in groups:
                groups[key] = []
            groups[key].append(sample)

        # Get list of group keys
        group_keys = list(groups.keys())
        random.Random(self.random_seed).shuffle(group_keys)

        # Calculate number of groups for each split
        n_groups = len(group_keys)
        n_test_groups = int(n_groups * self.test_size)
        n_val_groups = int(n_groups * self.val_size) if self.val_size > 0 else 0
        n_train_groups = n_groups - n_test_groups - n_val_groups

        # Split groups
        test_groups = group_keys[:n_test_groups]
        val_groups = group_keys[n_test_groups : n_test_groups + n_val_groups] if n_val_groups > 0 else []
        train_groups = group_keys[n_test_groups + n_val_groups :]

        # Collect samples
        train = [s for g in train_groups for s in groups[g]]
        val = [s for g in val_groups for s in groups[g]] if val_groups else []
        test = [s for g in test_groups for s in groups[g]]

        logger.info(f"Split {len(samples)} samples: {len(train)} train, {len(val)} val, {len(test)} test")

        return train, val, test if val else (train, test, None)
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_dataset.py::test_splitter -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/dataset/splitter.py tests/test_dataset.py
git commit -m "feat: implement dataset splitter with stratification support"
```

---

## Task 5: Vector Store - Chroma DB Implementation

**Files:**
- Create: `src/vector_store/base.py`
- Create: `src/vector_store/chroma_store.py`
- Test: `tests/test_vector_store.py`

**Step 1: Write failing test**

`tests/test_vector_store.py`:

```python
import pytest
from src.vector_store.chroma_store import ChromaVectorStore
from src.config.settings import settings


def test_chroma_store_init():
    """Test Chroma store initialization."""
    store = ChromaVectorStore(collection_name="test")
    assert store.collection_name == "test"


def test_chroma_store_add_documents():
    """Test adding documents to Chroma."""
    store = ChromaVectorStore(collection_name="test", persist_directory="data/vectors/test")

    # Clear existing
    store.clear()

    documents = [
        {"id": "doc1", "text": "这是一段测试文本。", "metadata": {"source": "test"}},
        {"id": "doc2", "text": "另一段测试文本。", "metadata": {"source": "test"}},
    ]

    store.add_documents(documents)

    # Verify count
    count = store.count()
    assert count == 2

    store.clear()


def test_chroma_store_search():
    """Test searching documents."""
    store = ChromaVectorStore(collection_name="test", persist_directory="data/vectors/test")
    store.clear()

    documents = [
        {"id": "doc1", "text": "Python是一种编程语言。", "metadata": {"category": "tech"}},
        {"id": "doc2", "text": "Java也是一种编程语言。", "metadata": {"category": "tech"}},
        {"id": "doc3", "text": "苹果是一种水果。", "metadata": {"category": "food"}},
    ]

    store.add_documents(documents)

    # Search for programming-related
    results = store.search("编程语言", top_k=2)

    assert len(results) <= 2
    assert all("doc_id" in r for r in results)

    store.clear()
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_vector_store.py -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement base interface**

`src/vector_store/base.py`:

```python
"""Base interface for vector store implementations."""

from abc import ABC, abstractmethod
from typing import List, Dict, Any, Optional


class VectorStore(ABC):
    """Abstract base class for vector stores."""

    @abstractmethod
    def add_documents(self, documents: List[Dict[str, Any]]) -> None:
        """
        Add documents to the vector store.

        Args:
            documents: List of documents with 'id', 'text', and optional 'metadata'
        """
        pass

    @abstractmethod
    def search(self, query: str, top_k: int = 5, **kwargs) -> List[Dict[str, Any]]:
        """
        Search for similar documents.

        Args:
            query: Search query text
            top_k: Number of results to return
            **kwargs: Additional search parameters

        Returns:
            List of search results with 'doc_id', 'text', 'score', 'metadata'
        """
        pass

    @abstractmethod
    def delete(self, doc_ids: List[str]) -> None:
        """Delete documents by IDs."""
        pass

    @abstractmethod
    def count(self) -> int:
        """Return the number of documents in the store."""
        pass

    @abstractmethod
    def clear(self) -> None:
        """Clear all documents from the store."""
        pass

    @abstractmethod
    def persist(self) -> None:
        """Persist the store to disk."""
        pass
```

**Step 4: Implement Chroma store**

`src/vector_store/chroma_store.py`:

```python
"""ChromaDB vector store implementation."""

from typing import List, Dict, Any, Optional
from pathlib import Path
import chromadb
from chromadb.config import Settings as ChromaSettings
from loguru import logger

from src.vector_store.base import VectorStore
from src.config.settings import settings


class ChromaVectorStore(VectorStore):
    """ChromaDB-based vector store."""

    def __init__(
        self,
        collection_name: str = "rag_documents",
        persist_directory: Optional[str] = None,
        embedding_model: Optional[str] = None,
    ):
        """
        Initialize Chroma vector store.

        Args:
            collection_name: Name of the Chroma collection
            persist_directory: Directory to persist data
            embedding_model: Embedding model name (defaults to settings)
        """
        self.collection_name = collection_name
        self.persist_directory = persist_directory or settings.chroma_persist_directory
        self.embedding_model = embedding_model or settings.embedding_model

        # Initialize Chroma client
        Path(self.persist_directory).mkdir(parents=True, exist_ok=True)

        self.client = chromadb.PersistentClient(
            path=self.persist_directory,
            settings=ChromaSettings(anonymized_telemetry=False),
        )

        # Get or create collection
        # Use a simple embedding function (will be replaced with proper one)
        self.collection = self.client.get_or_create_collection(
            name=collection_name,
            metadata={"hnsw:space": "cosine"},
        )

        logger.info(f"Chroma store initialized: {collection_name} at {self.persist_directory}")

    def add_documents(self, documents: List[Dict[str, Any]]) -> None:
        """Add documents to the vector store."""
        if not documents:
            return

        ids = [doc["id"] for doc in documents]
        texts = [doc["text"] for doc in documents]
        metadatas = [doc.get("metadata", {}) for doc in documents]

        # Add to collection
        self.collection.add(
            ids=ids,
            documents=texts,
            metadatas=metadatas,
        )

        logger.info(f"Added {len(documents)} documents to {self.collection_name}")

    def search(
        self,
        query: str,
        top_k: int = 5,
        filter: Optional[Dict[str, Any]] = None,
    ) -> List[Dict[str, Any]]:
        """Search for similar documents."""
        results = self.collection.query(
            query_texts=[query],
            n_results=top_k,
            where=filter,
        )

        # Format results
        formatted = []
        if results["ids"] and results["ids"][0]:
            for i, doc_id in enumerate(results["ids"][0]):
                formatted.append(
                    {
                        "doc_id": doc_id,
                        "text": results["documents"][0][i] if results["documents"] else "",
                        "score": 1 - results["distances"][0][i] if results.get("distances") else 0.0,
                        "metadata": results["metadatas"][0][i] if results.get("metadatas") else {},
                    }
                )

        return formatted

    def delete(self, doc_ids: List[str]) -> None:
        """Delete documents by IDs."""
        self.collection.delete(ids=doc_ids)
        logger.info(f"Deleted {len(doc_ids)} documents from {self.collection_name}")

    def count(self) -> int:
        """Return the number of documents in the store."""
        return self.collection.count()

    def clear(self) -> None:
        """Clear all documents from the store."""
        # Delete and recreate collection
        self.client.delete_collection(name=self.collection_name)
        self.collection = self.client.get_or_create_collection(
            name=self.collection_name,
            metadata={"hnsw:space": "cosine"},
        )
        logger.info(f"Cleared collection {self.collection_name}")

    def persist(self) -> None:
        """Persist the store to disk."""
        # Chroma persistent client auto-saves, but we can ensure flush
        logger.info(f"Persisted {self.collection_name} to {self.persist_directory}")
```

**Step 5: Run test to verify it passes**

Run:
```bash
pytest tests/test_vector_store.py -v
```

Expected: PASS

**Step 6: Commit**

```bash
git add src/vector_store tests/test_vector_store.py
git commit -m "feat: implement ChromaDB vector store"
```

---

## Task 6: Vector Store - FAISS Implementation

**Files:**
- Create: `src/vector_store/faiss_store.py`
- Test: `tests/test_vector_store.py` (add tests)

**Step 1: Write failing test**

`tests/test_vector_store.py` (add):

```python
from src.vector_store.faiss_store import FaissVectorStore


def test_faiss_store_add_and_search():
    """Test FAISS store add and search."""
    store = FaissVectorStore(index_path="data/vectors/test_faiss.index")
    store.clear()

    documents = [
        {"id": "doc1", "text": "机器学习是人工智能的一个分支。"},
        {"id": "doc2", "text": "深度学习使用神经网络。"},
        {"id": "doc3", "text": "今天天气很好。"},
    ]

    store.add_documents(documents)

    results = store.search("人工智能", top_k=2)

    assert len(results) <= 2
    # First result should be more relevant
    if len(results) >= 2:
        assert results[0]["score"] >= results[1]["score"]

    store.clear()
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_vector_store.py::test_faiss_store_add_and_search -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement FAISS store**

`src/vector_store/faiss_store.py`:

```python
"""FAISS vector store implementation."""

from typing import List, Dict, Any, Optional
from pathlib import Path
import pickle
import numpy as np
import faiss
from sentence_transformers import SentenceTransformer
from loguru import logger

from src.vector_store.base import VectorStore
from src.config.settings import settings


class FaissVectorStore(VectorStore):
    """FAISS-based vector store with document storage."""

    def __init__(
        self,
        index_path: str = "data/vectors/faiss.index",
        embedding_model: Optional[str] = None,
        index_type: str = "flat",
    ):
        """
        Initialize FAISS vector store.

        Args:
            index_path: Path to save/load FAISS index
            embedding_model: Embedding model name
            index_type: FAISS index type ('flat', 'ivf', 'hnsw')
        """
        self.index_path = Path(index_path)
        self.embedding_model_name = embedding_model or settings.embedding_model
        self.index_type = index_type

        # Initialize embedding model
        self.encoder = SentenceTransformer(self.embedding_model_name)
        self.dimension = self.encoder.get_sentence_embedding_dimension()

        # Initialize index and document store
        self.index = self._create_index()
        self.documents: Dict[str, Dict[str, Any]] = {}

        # Try to load existing index
        self._load()

        logger.info(f"FAISS store initialized at {self.index_path}")

    def _create_index(self) -> faiss.Index:
        """Create FAISS index based on type."""
        if self.index_type == "flat":
            return faiss.IndexFlatIP(self.dimension)  # Inner product (cosine similar)
        elif self.index_type == "ivf":
            quantizer = faiss.IndexFlatIP(self.dimension)
            return faiss.IndexIVFFlat(quantizer, self.dimension, 100)
        elif self.index_type == "hnsw":
            return faiss.IndexHNSWFlat(self.dimension, 32)
        else:
            return faiss.IndexFlatIP(self.dimension)

    def _encode(self, texts: List[str]) -> np.ndarray:
        """Encode texts to embeddings."""
        embeddings = self.encoder.encode(texts, convert_to_numpy=True)
        # Normalize for cosine similarity
        faiss.normalize_L2(embeddings)
        return embeddings.astype("float32")

    def add_documents(self, documents: List[Dict[str, Any]]) -> None:
        """Add documents to the vector store."""
        if not documents:
            return

        ids = [doc["id"] for doc in documents]
        texts = [doc["text"] for doc in documents]

        # Encode
        embeddings = self._encode(texts)

        # Add to index
        start_idx = self.index.ntotal
        self.index.add(embeddings)

        # Store documents
        for i, (doc_id, doc) in enumerate(zip(ids, documents)):
            self.documents[doc_id] = {
                **doc,
                "index": start_idx + i,
            }

        logger.info(f"Added {len(documents)} documents to FAISS index")

    def search(self, query: str, top_k: int = 5, **kwargs) -> List[Dict[str, Any]]:
        """Search for similar documents."""
        if self.index.ntotal == 0:
            return []

        # Encode query
        query_embedding = self._encode([query])

        # Search
        scores, indices = self.index.search(query_embedding, min(top_k, self.index.ntotal))

        # Format results
        results = []
        id_to_doc = {v["index"]: k for k, v in self.documents.items()}

        for score, idx in zip(scores[0], indices[0]):
            if idx >= 0:  # FAISS returns -1 for invalid indices
                doc_id = id_to_doc.get(idx)
                if doc_id and doc_id in self.documents:
                    doc = self.documents[doc_id]
                    results.append(
                        {
                            "doc_id": doc_id,
                            "text": doc.get("text", ""),
                            "score": float(score),
                            "metadata": doc.get("metadata", {}),
                        }
                    )

        return results

    def delete(self, doc_ids: List[str]) -> None:
        """Delete documents by IDs (requires rebuild)."""
        # FAISS doesn't support efficient deletion, so we rebuild
        remaining_docs = [doc for doc_id, doc in self.documents.items() if doc_id not in doc_ids]

        self.clear()
        if remaining_docs:
            self.add_documents(remaining_docs)

        logger.info(f"Deleted {len(doc_ids)} documents (rebuilt index)")

    def count(self) -> int:
        """Return the number of documents in the store."""
        return self.index.ntotal

    def clear(self) -> None:
        """Clear all documents from the store."""
        self.index = self._create_index()
        self.documents.clear()
        logger.info("Cleared FAISS index")

    def persist(self) -> None:
        """Persist the store to disk."""
        self.index_path.parent.mkdir(parents=True, exist_ok=True)

        # Save index
        faiss.write_index(self.index, str(self.index_path))

        # Save documents
        doc_path = self.index_path.with_suffix(".pkl")
        with open(doc_path, "wb") as f:
            pickle.dump(self.documents, f)

        logger.info(f"Persisted FAISS index to {self.index_path}")

    def _load(self) -> None:
        """Load existing index from disk."""
        if self.index_path.exists():
            try:
                self.index = faiss.read_index(str(self.index_path))

                doc_path = self.index_path.with_suffix(".pkl")
                if doc_path.exists():
                    with open(doc_path, "rb") as f:
                        self.documents = pickle.load(f)

                logger.info(f"Loaded FAISS index with {self.index.ntotal} documents")
            except Exception as e:
                logger.warning(f"Failed to load FAISS index: {e}")
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_vector_store.py::test_faiss_store_add_and_search -v
```

Expected: PASS

**Step 5: Add factory function**

`src/vector_store/__init__.py`:

```python
"""Vector store factory and implementations."""

from src.vector_store.base import VectorStore
from src.vector_store.chroma_store import ChromaVectorStore
from src.vector_store.faiss_store import FaissVectorStore
from src.config.settings import settings


def create_vector_store(**kwargs) -> VectorStore:
    """
    Create a vector store based on settings.

    Returns:
        VectorStore instance
    """
    store_type = kwargs.get("store_type", settings.vector_store_type)

    if store_type == "chroma":
        return ChromaVectorStore(**kwargs)
    elif store_type == "faiss":
        return FaissVectorStore(**kwargs)
    else:
        raise ValueError(f"Unknown vector store type: {store_type}")


__all__ = ["VectorStore", "ChromaVectorStore", "FaissVectorStore", "create_vector_store"]
```

**Step 6: Commit**

```bash
git add src/vector_store tests/test_vector_store.py
git commit -m "feat: implement FAISS vector store with factory pattern"
```

---

## Task 7: RAG Module - Retriever

**Files:**
- Create: `src/rag/retriever.py`
- Test: `tests/test_rag.py`

**Step 1: Write failing test**

`tests/test_rag.py`:

```python
from src.rag.retriever import DocumentRetriever, RetrievalResult
from src.vector_store import create_vector_store


def test_retriever_init():
    """Test retriever initialization."""
    store = create_vector_store(collection_name="test")
    retriever = DocumentRetriever(vector_store=store)
    assert retriever is not None


def test_retriever_retrieve():
    """Test document retrieval."""
    store = create_vector_store(collection_name="test_retriever")
    store.clear()

    # Add documents
    documents = [
        {"id": "doc1", "text": "Python是一种广泛使用的编程语言。", "metadata": {"topic": "python"}},
        {"id": "doc2", "text": "Java是另一种流行的编程语言。", "metadata": {"topic": "java"}},
        {"id": "doc3", "text": "苹果是常见的水果。", "metadata": {"topic": "fruit"}},
    ]
    store.add_documents(documents)

    # Test retrieval
    retriever = DocumentRetriever(vector_store=store, top_k=2)
    results = retriever.retrieve("编程语言")

    assert len(results) <= 2
    assert all(isinstance(r, RetrievalResult) for r in results)
    assert results[0].score >= results[-1].score  # Sorted by score

    store.clear()
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_rag.py -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement retriever**

`src/rag/retriever.py`:

```python
"""Document retrieval for RAG pipeline."""

from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
from loguru import logger

from src.vector_store.base import VectorStore


class RetrievalResult(BaseModel):
    """Result from document retrieval."""

    document_id: str = Field(description="Document ID")
    content: str = Field(description="Document text content")
    score: float = Field(description="Similarity score", ge=0, le=1)
    rank: int = Field(description="Rank position", ge=1)
    metadata: Dict[str, Any] = Field(default_factory=dict, description="Document metadata")


class DocumentRetriever:
    """Retrieves documents for RAG pipeline."""

    def __init__(
        self,
        vector_store: VectorStore,
        top_k: int = 5,
        score_threshold: float = 0.0,
        rerank: bool = False,
    ):
        """
        Initialize document retriever.

        Args:
            vector_store: Vector store to search
            top_k: Number of documents to retrieve
            score_threshold: Minimum similarity score
            rerank: Whether to apply reranking
        """
        self.vector_store = vector_store
        self.top_k = top_k
        self.score_threshold = score_threshold
        self.rerank = rerank

    def retrieve(self, query: str, filters: Optional[Dict[str, Any]] = None) -> List[RetrievalResult]:
        """
        Retrieve documents for a query.

        Args:
            query: Search query
            filters: Optional metadata filters

        Returns:
            List of RetrievalResult objects, sorted by score
        """
        # Search vector store
        raw_results = self.vector_store.search(query, top_k=self.top_k * 2, filter=filters)

        # Filter by threshold
        filtered = [r for r in raw_results if r["score"] >= self.score_threshold]

        # Take top_k
        top_results = filtered[: self.top_k]

        # Format results
        results = []
        for i, raw in enumerate(top_results):
            results.append(
                RetrievalResult(
                    document_id=raw["doc_id"],
                    content=raw["text"],
                    score=raw["score"],
                    rank=i + 1,
                    metadata=raw.get("metadata", {}),
                )
            )

        logger.debug(f"Retrieved {len(results)} documents for query: {query[:50]}...")
        return results

    def retrieve_batch(
        self, queries: List[str], filters: Optional[Dict[str, Any]] = None
    ) -> List[List[RetrievalResult]]:
        """
        Retrieve documents for multiple queries.

        Args:
            queries: List of search queries
            filters: Optional metadata filters

        Returns:
            List of retrieval result lists
        """
        results = []
        for query in queries:
            results.append(self.retrieve(query, filters))
        return results

    def get_context_string(self, results: List[RetrievalResult], separator: str = "\n\n") -> str:
        """
        Convert retrieval results to context string.

        Args:
            results: Retrieval results
            separator: Separator between documents

        Returns:
            Concatenated context string
        """
        contexts = [f"[文档 {r.rank}] {r.content}" for r in results]
        return separator.join(contexts)
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_rag.py -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/rag/retriever.py tests/test_rag.py
git commit -m "feat: implement document retriever"
```

---

## Task 8: RAG Module - Generator

**Files:**
- Create: `src/rag/generator.py`
- Test: `tests/test_rag.py` (add tests)

**Step 1: Write failing test**

`tests/test_rag.py` (add):

```python
from src.rag.generator import AnswerGenerator
from unittest.mock import Mock, patch


@patch("src.rag.generator.openai")
def test_generator_generate(mock_openai):
    """Test answer generation."""
    # Mock OpenAI response
    mock_client = Mock()
    mock_response = Mock()
    mock_response.choices = [Mock(message=Mock(content="测试答案"))]
    mock_client.chat.completions.create.return_value = mock_response
    mock_openai.OpenAI.return_value = mock_client

    generator = AnswerGenerator(model="gpt-3.5-turbo")
    result = generator.generate("测试问题", context="测试上下文")

    assert result == "测试答案"
    assert "测试问题" in str(mock_client.chat.completions.create.call_args)
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_rag.py::test_generator_generate -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement generator**

`src/rag/generator.py`:

```python
"""Answer generation for RAG pipeline."""

from typing import List, Dict, Any, Optional
from openai import OpenAI
from loguru import logger

from src.config.settings import settings
from src.config.prompts import RAG_GENERATION_PROMPT
from src.rag.retriever import RetrievalResult


class AnswerGenerator:
    """Generates answers using LLM with retrieved context."""

    def __init__(
        self,
        model: Optional[str] = None,
        api_key: Optional[str] = None,
        base_url: Optional[str] = None,
        temperature: float = 0.7,
        prompt_template: Optional[str] = None,
    ):
        """
        Initialize answer generator.

        Args:
            model: LLM model name
            api_key: OpenAI API key
            base_url: API base URL
            temperature: Generation temperature
            prompt_template: Custom prompt template
        """
        self.model = model or settings.llm_model
        self.api_key = api_key or settings.openai_api_key
        self.base_url = base_url or settings.openai_base_url
        self.temperature = temperature
        self.prompt_template = prompt_template or RAG_GENERATION_PROMPT

        # Initialize client
        self.client = OpenAI(api_key=self.api_key, base_url=self.base_url)

        logger.info(f"Answer generator initialized with model: {self.model}")

    def generate(
        self,
        question: str,
        context: str,
        max_tokens: int = 500,
    ) -> str:
        """
        Generate answer for a question with context.

        Args:
            question: User question
            context: Retrieved context
            max_tokens: Maximum tokens in response

        Returns:
            Generated answer
        """
        # Format prompt
        prompt = self.prompt_template.format(context=context, question=question)

        try:
            response = self.client.chat.completions.create(
                model=self.model,
                messages=[
                    {"role": "system", "content": "你是一个专业的问答助手。"},
                    {"role": "user", "content": prompt},
                ],
                temperature=self.temperature,
                max_tokens=max_tokens,
            )

            answer = response.choices[0].message.content.strip()
            logger.debug(f"Generated answer for: {question[:50]}...")
            return answer

        except Exception as e:
            logger.error(f"Generation failed: {e}")
            return ""

    def generate_batch(
        self,
        questions: List[str],
        contexts: List[str],
        max_tokens: int = 500,
    ) -> List[str]:
        """
        Generate answers for multiple questions.

        Args:
            questions: List of questions
            contexts: List of contexts (same length as questions)
            max_tokens: Maximum tokens per response

        Returns:
            List of generated answers
        """
        if len(questions) != len(contexts):
            raise ValueError("Questions and contexts must have same length")

        answers = []
        for question, context in zip(questions, contexts):
            answer = self.generate(question, context, max_tokens)
            answers.append(answer)

        return answers

    def generate_with_retrieval_results(
        self,
        question: str,
        retrieval_results: List[RetrievalResult],
        max_tokens: int = 500,
    ) -> str:
        """
        Generate answer using retrieval results.

        Args:
            question: User question
            retrieval_results: Retrieved documents
            max_tokens: Maximum tokens in response

        Returns:
            Generated answer
        """
        # Format context from retrieval results
        context_parts = []
        for result in retrieval_results:
            context_parts.append(f"[{result.rank}] {result.content}")

        context = "\n\n".join(context_parts)

        return self.generate(question, context, max_tokens)
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_rag.py::test_generator_generate -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/rag/generator.py tests/test_rag.py
git commit -m "feat: implement answer generator with LLM"
```

---

## Task 9: RAG Module - Pipeline

**Files:**
- Create: `src/rag/pipeline.py`
- Test: `tests/test_rag.py` (add tests)

**Step 1: Write failing test**

`tests/test_rag.py` (add):

```python
from src.rag.pipeline import RAGPipeline
from src.rag.retriever import DocumentRetriever
from src.rag.generator import AnswerGenerator
from src.vector_store import create_vector_store


@patch("src.rag.generator.openai")
def test_rag_pipeline_run(mock_openai):
    """Test RAG pipeline end-to-end."""
    # Mock LLM response
    mock_client = Mock()
    mock_response = Mock()
    mock_response.choices = [Mock(message=Mock(content="Python是一种编程语言"))]
    mock_client.chat.completions.create.return_value = mock_response
    mock_openai.OpenAI.return_value = mock_client

    # Setup
    store = create_vector_store(collection_name="test_pipeline")
    store.clear()

    documents = [
        {"id": "doc1", "text": "Python是一种广泛使用的编程语言。"},
        {"id": "doc2", "text": "Java是面向对象的编程语言。"},
    ]
    store.add_documents(documents)

    retriever = DocumentRetriever(vector_store=store, top_k=2)
    generator = AnswerGenerator(model="gpt-3.5-turbo")
    pipeline = RAGPipeline(retriever=retriever, generator=generator)

    # Run
    result = pipeline.run("什么是Python？")

    assert result.question == "什么是Python？"
    assert result.answer == "Python是一种编程语言"
    assert len(result.retrieved_docs) > 0
    assert result.retrieval_time_ms >= 0
    assert result.generation_time_ms >= 0

    store.clear()
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_rag.py::test_rag_pipeline_run -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement pipeline**

`src/rag/pipeline.py`:

```python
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
        include_retrieval_metadata: bool = True,
    ):
        """
        Initialize RAG pipeline.

        Args:
            retriever: Document retriever
            generator: Answer generator
            include_retrieval_metadata: Whether to include retrieval metadata in context
        """
        self.retriever = retriever
        self.generator = generator
        self.include_retrieval_metadata = include_retrieval_metadata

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
            return RAGResult(
                question=question,
                answer="",
                retrieved_docs=[],
                retrieval_time_ms=0,
                generation_time_ms=0,
                error=str(e),
            )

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
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_rag.py::test_rag_pipeline_run -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/rag/pipeline.py tests/test_rag.py
git commit -m "feat: implement RAG pipeline with retrieval and generation"
```

---

## Task 10: Evaluation Module - RAGAS Evaluator

**Files:**
- Create: `src/evaluation/ragas_evaluator.py`
- Test: `tests/test_evaluation.py`

**Step 1: Write failing test**

`tests/test_evaluation.py`:

```python
from src.evaluation.ragas_evaluator import RagasEvaluator
from src.dataset.rag_converter import RagSample
from src.rag.pipeline import RAGPipeline, RAGResult


def test_ragas_evaluator_init():
    """Test RAGAS evaluator initialization."""
    evaluator = RagasEvaluator()
    assert evaluator is not None


def test_ragas_evaluator_evaluate_sample():
    """Test evaluating a single sample."""
    evaluator = RagasEvaluator()

    # Mock RAG result
    result = RAGResult(
        question="什么是Python？",
        answer="Python是一种编程语言。",
        retrieved_docs=[
            RetrievalResult(
                document_id="doc1", content="Python是编程语言", score=0.9, rank=1, metadata={}
            )
        ],
        retrieval_time_ms=100,
        generation_time_ms=200,
    )

    # Mock sample
    sample = RagSample(
        sample_id="test-001",
        question="什么是Python？",
        reference_answer="Python是一种高级编程语言。",
        contexts=["Python是编程语言"],
        document_id="doc1",
    )

    metrics = evaluator.evaluate_sample(result, sample)

    assert "faithfulness" in metrics
    assert "answer_relevancy" in metrics
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_evaluation.py -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement RAGAS evaluator**

`src/evaluation/ragas_evaluator.py`:

```python
"""RAGAS-based evaluation for RAG systems."""

from typing import List, Dict, Any, Optional
from loguru import logger

try:
    from ragas import evaluate
    from ragas.metrics import (
        faithfulness,
        answer_relevancy,
        context_precision,
        context_recall,
    )
    from datasets import Dataset

    RAGAS_AVAILABLE = True
except ImportError:
    RAGAS_AVAILABLE = False
    logger.warning("RAGAS not available. Install with: pip install ragas")

from src.dataset.rag_converter import RagSample
from src.rag.pipeline import RAGResult


class RagasEvaluator:
    """Evaluator using RAGAS framework."""

    def __init__(
        self,
        metrics: Optional[List[str]] = None,
        batch_size: int = 10,
    ):
        """
        Initialize RAGAS evaluator.

        Args:
            metrics: List of metric names to compute
            batch_size: Batch size for evaluation
        """
        if not RAGAS_AVAILABLE:
            raise ImportError("RAGAS is not installed. Install with: pip install ragas")

        self.metrics = metrics or ["faithfulness", "answer_relevancy", "context_precision"]
        self.batch_size = batch_size

        # Map metric names to RAGAS metrics
        self.metric_map = {
            "faithfulness": faithfulness,
            "answer_relevancy": answer_relevancy,
            "context_precision": context_precision,
            "context_recall": context_recall,
        }

    def evaluate_sample(
        self, result: RAGResult, sample: RagSample
    ) -> Dict[str, float]:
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
        ragas_metrics = [self.metric_map[m] for m in self.metrics if m in self.metric_map]

        # Run evaluation
        try:
            scores = evaluate(dataset, metrics=ragas_metrics)

            # Extract scores
            result_metrics = {}
            for metric_name in self.metrics:
                if metric_name in scores.column_names:
                    value = scores[metric_name][0]
                    result_metrics[metric_name] = float(value) if value is not None else 0.0

            return result_metrics

        except Exception as e:
            logger.error(f"RAGAS evaluation failed: {e}")
            return {metric: 0.0 for metric in self.metrics}

    def evaluate_batch(
        self, results: List[RAGResult], samples: List[RagSample]
    ) -> Dict[str, Any]:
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
        ragas_metrics = [self.metric_map[m] for m in self.metrics if m in self.metric_map]

        # Run evaluation
        try:
            scores = evaluate(dataset, metrics=ragas_metrics)

            # Compute statistics
            summary = {}
            for metric_name in self.metrics:
                if metric_name in scores.column_names:
                    values = scores[metric_name]
                    valid_values = [v for v in values if v is not None]

                    if valid_values:
                        summary[metric_name] = {
                            "mean": float(sum(valid_values) / len(valid_values)),
                            "min": float(min(valid_values)),
                            "max": float(max(valid_values)),
                            "count": len(valid_values),
                        }

            return {
                "metrics": summary,
                "raw_scores": scores.to_dict(),
            }

        except Exception as e:
            logger.error(f"RAGAS batch evaluation failed: {e}")
            return {"metrics": {}, "raw_scores": {}, "error": str(e)}
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_evaluation.py -v
```

Expected: PASS (may skip if RAGAS not installed)

**Step 5: Commit**

```bash
git add src/evaluation/ragas_evaluator.py tests/test_evaluation.py
git commit -m "feat: implement RAGAS-based evaluator"
```

---

## Task 11: Evaluation Module - Retrieval Metrics

**Files:**
- Create: `src/evaluation/retrieval_metrics.py`
- Test: `tests/test_evaluation.py` (add tests)

**Step 1: Write failing test**

`tests/test_evaluation.py` (add):

```python
from src.evaluation.retrieval_metrics import RetrievalMetrics, RetrievalMetricsCalculator
from src.rag.retriever import RetrievalResult


def test_retrieval_metrics_calculator():
    """Test retrieval metrics calculation."""
    calculator = RetrievalMetricsCalculator()

    # Mock retrieved results
    retrieved = [
        RetrievalResult(document_id="doc1", content="content1", score=0.9, rank=1, metadata={}),
        RetrievalResult(document_id="doc2", content="content2", score=0.8, rank=2, metadata={}),
        RetrievalResult(document_id="doc3", content="content3", score=0.7, rank=3, metadata={}),
        RetrievalResult(document_id="doc4", content="content4", score=0.6, rank=4, metadata={}),
        RetrievalResult(document_id="doc5", content="content5", score=0.5, rank=5, metadata={}),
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
        RetrievalMetrics(precision_at_1=1.0, recall_at_5=0.6, ndcg=0.8, mrr=1.0, map_score=0.7),
        RetrievalMetrics(precision_at_1=0.0, recall_at_5=0.4, ndcg=0.5, mrr=0.0, map_score=0.3),
    ]

    avg = calculator.average(metrics_list)

    assert avg.precision_at_1 == 0.5
    assert avg.recall_at_5 == 0.5
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_evaluation.py::test_retrieval_metrics -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement retrieval metrics**

`src/evaluation/retrieval_metrics.py`:

```python
"""Retrieval quality metrics for RAG evaluation."""

from typing import List, Set, Dict, Any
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
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_evaluation.py::test_retrieval_metrics -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/evaluation/retrieval_metrics.py tests/test_evaluation.py
git commit -m "feat: implement retrieval quality metrics (P@K, R@K, MRR, NDCG, MAP)"
```

---

## Task 12: Evaluation Module - Generation Metrics

**Files:**
- Create: `src/evaluation/generation_metrics.py`
- Test: `tests/test_evaluation.py` (add tests)

**Step 1: Write failing test**

`tests/test_evaluation.py` (add):

```python
from src.evaluation.generation_metrics import GenerationMetricsCalculator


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


def test_generation_metrics_bleu():
    """Test BLEU score calculation."""
    calculator = GenerationMetricsCalculator()

    score = calculator.bleu("Python是编程语言", "Python是编程语言")
    assert score > 0  # Exact match should have high BLEU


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
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_evaluation.py::test_generation_metrics -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement generation metrics**

`src/evaluation/generation_metrics.py`:

```python
"""Generation quality metrics for RAG evaluation."""

from typing import Dict, Any, List
from loguru import logger
import re

try:
    from nltk.translate.bleu_score import sentence_bleu, SmoothingFunction
    from nltk.tokenize import word_tokenize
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
            self.rouge_scorer = rouge_scorer.RougeScorer(["rouge1", "rouge2", "rougeL"], use_stemmer=True)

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
        # Normalize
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
            # Tokenize
            ref_tokens = word_tokenize(reference, language="chinese")
            gen_tokens = word_tokenize(generated, language="chinese")

            if not gen_tokens:
                return 0.0

            # Calculate BLEU with smoothing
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
        # Remove extra whitespace
        text = re.sub(r"\s+", " ", text)
        return text.strip().lower()

    def _tokenize(self, text: str) -> List[str]:
        """Simple tokenization for Chinese text."""
        # For Chinese, use character-level tokenization
        # For better results, consider using jieba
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
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_evaluation.py::test_generation_metrics -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/evaluation/generation_metrics.py tests/test_evaluation.py
git commit -m "feat: implement generation quality metrics (EM, F1, BLEU, ROUGE)"
```

---

## Task 13: Evaluation Module - Performance Tracker

**Files:**
- Create: `src/evaluation/performance_tracker.py`
- Test: `tests/test_evaluation.py` (add tests)

**Step 1: Write failing test**

`tests/test_evaluation.py` (add):

```python
from src.evaluation.performance_tracker import PerformanceTracker, PerformanceMetrics


def test_performance_tracker():
    """Test performance tracking."""
    tracker = PerformanceTracker()

    # Track some operations
    tracker.start("retrieval")
    tracker.end("retrieval")

    tracker.start("generation")
    tracker.end("generation")

    metrics = tracker.get_summary()

    assert metrics["retrieval"]["count"] == 1
    assert metrics["retrieval"]["total_ms"] > 0
    assert metrics["generation"]["count"] == 1


def test_performance_metrics_aggregation():
    """Test aggregating performance metrics."""
    tracker = PerformanceTracker()

    for _ in range(5):
        tracker.start("test")
        tracker.end("test")

    summary = tracker.get_summary()

    assert summary["test"]["count"] == 5
    assert summary["test"]["avg_ms"] > 0
    assert summary["test"]["min_ms"] <= summary["test"]["max_ms"]
```

**Step 2: Run test to verify it fails**

Run:
```bash
pytest tests/test_evaluation.py::test_performance_tracker -v
```

Expected: FAIL with "ModuleNotFoundError"

**Step 3: Implement performance tracker**

`src/evaluation/performance_tracker.py`:

```python
"""Performance tracking for RAG evaluation."""

from typing import Dict, Any, List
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

    def get_summary(self) -> Dict[str, Dict[str, Any]]:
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
            return PerformanceMetrics(count=0, total_ms=0, avg_ms=0, min_ms=0, max_ms=0)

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
```

**Step 4: Run test to verify it passes**

Run:
```bash
pytest tests/test_evaluation.py::test_performance_tracker -v
```

Expected: PASS

**Step 5: Commit**

```bash
git add src/evaluation/performance_tracker.py tests/test_evaluation.py
git commit -m "feat: implement performance tracker with timing and percentiles"
```

---

## Task 14: Main Evaluation Runner

**Files:**
- Create: `src/evaluation/runner.py`
- Update: `run_evaluation.py`

**Step 1: Update main entry point**

Update `run_evaluation.py`:

```python
#!/usr/bin/env python3
"""
RAG Evaluation System - Main Entry Point

Usage:
    python run_evaluation.py --dataset data/processed/rag_dataset.json
    python run_evaluation.py --quick-test
"""

import argparse
import sys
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
from src.evaluation.ragas_evaluator import RagasEvaluator
from src.evaluation.retrieval_metrics import RetrievalMetricsCalculator
from src.evaluation.generation_metrics import GenerationMetricsCalculator
from src.evaluation.performance_tracker import PerformanceTracker


def load_samples(dataset_path: str) -> list[RagSample]:
    """Load RAG samples from file."""
    converter = CMRC2018ToRAGConverter()
    return converter.load_rag_dataset(dataset_path)


def run_evaluation(
    samples: list[RagSample],
    top_k: int = 5,
    output_dir: str = "reports",
) -> dict:
    """
    Run full evaluation on samples.

    Args:
        samples: List of RAG samples
        top_k: Number of documents to retrieve
        output_dir: Output directory for reports

    Returns:
        Evaluation results dictionary
    """
    logger.info(f"Starting evaluation on {len(samples)} samples...")

    # Initialize components
    vector_store = create_vector_store(collection_name="evaluation")
    retriever = DocumentRetriever(vector_store=vector_store, top_k=top_k)
    generator = AnswerGenerator()
    pipeline = RAGPipeline(retriever=retriever, generator=generator)

    # Initialize evaluators
    ragas_eval = RagasEvaluator()
    retrieval_eval = RetrievalMetricsCalculator()
    generation_eval = GenerationMetricsCalculator()
    perf_tracker = PerformanceTracker()

    # Index documents
    logger.info("Indexing documents...")
    all_docs = []
    for sample in samples:
        for i, context in enumerate(sample.contexts):
            all_docs.append({
                "id": f"{sample.document_id}_chunk_{i}",
                "text": context,
                "metadata": {"sample_id": sample.sample_id, "document_id": sample.document_id},
            })

    vector_store.clear()
    vector_store.add_documents(all_docs)

    # Run pipeline on each sample
    results = []
    for i, sample in enumerate(samples):
        logger.info(f"Processing sample {i+1}/{len(samples)}: {sample.sample_id}")

        perf_tracker.start("total")
        perf_tracker.start("retrieval")
        perf_tracker.start("generation")

        result = pipeline.run(sample.question)

        perf_tracker.end("generation")
        perf_tracker.end("retrieval")
        perf_tracker.end("total")

        results.append(result)

    # Calculate metrics
    logger.info("Calculating metrics...")

    # RAGAS metrics
    ragas_results = ragas_eval.evaluate_batch(results, samples)

    # Retrieval metrics (need relevant IDs - for now use document_id)
    retrieval_metrics_list = []
    for result, sample in zip(results, samples):
        relevant_ids = {sample.document_id}
        ret_metrics = retrieval_eval.calculate(
            result.retrieved_docs, relevant_ids, k_values=[1, 3, 5]
        )
        retrieval_metrics_list.append(ret_metrics)

    avg_retrieval = retrieval_eval.average(retrieval_metrics_list)

    # Generation metrics
    generation_metrics = generation_eval.calculate_batch(
        [r.answer for r in results],
        [s.reference_answer for s in samples],
    )

    # Performance metrics
    perf_summary = perf_tracker.get_summary()

    # Compile results
    evaluation_report = {
        "run_id": f"eval_{int(time.time())}",
        "num_samples": len(samples),
        "config": {
            "top_k": top_k,
            "embedding_model": settings.embedding_model,
            "llm_model": settings.llm_model,
        },
        "ragas_metrics": ragas_results.get("metrics", {}),
        "retrieval_metrics": {
            "precision_at_1": avg_retrieval.precision_at_1,
            "precision_at_3": avg_retrieval.precision_at_3,
            "precision_at_5": avg_retrieval.precision_at_5,
            "recall_at_3": avg_retrieval.recall_at_3,
            "recall_at_5": avg_retrieval.recall_at_5,
            "mrr": avg_retrieval.mrr,
            "ndcg": avg_retrieval.ndcg,
            "map": avg_retrieval.map_score,
        },
        "generation_metrics": generation_metrics,
        "performance_metrics": perf_summary,
    }

    # Save report
    output_path = Path(output_dir)
    output_path.mkdir(parents=True, exist_ok=True)

    report_file = output_path / f"evaluation_report_{int(time.time())}.json"
    with open(report_file, "w", encoding="utf-8") as f:
        json.dump(evaluation_report, f, ensure_ascii=False, indent=2)

    logger.info(f"Evaluation complete! Report saved to {report_file}")

    return evaluation_report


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
    logger.info(f"RAGAS Faithfulness: {results['ragas_metrics'].get('faithfulness', {}).get('mean', 0):.3f}")
    logger.info(f"RAGAS Answer Relevancy: {results['ragas_metrics'].get('answer_relevancy', {}).get('mean', 0):.3f}")
    logger.info(f"Retrieval MRR: {results['retrieval_metrics']['mrr']:.3f}")
    logger.info(f"Retrieval NDCG: {results['retrieval_metrics']['ndcg']:.3f}")
    logger.info(f"Generation F1: {results['generation_metrics']['f1']:.3f}")
    logger.info(f"Generation BLEU: {results['generation_metrics']['bleu']:.3f}")
    if "total" in results["performance_metrics"]:
        logger.info(f"Avg Total Time: {results['performance_metrics']['total']['avg_ms']:.1f}ms")
    logger.info("=" * 60)


if __name__ == "__main__":
    main()
```

**Step 2: Create evaluation runner module**

`src/evaluation/runner.py`:

```python
"""Evaluation runner orchestrating the full evaluation process."""

import time
from typing import List, Dict, Any, Optional
from pathlib import Path
import json
from loguru import logger

from src.dataset.rag_converter import RagSample
from.src.vector_store.base import VectorStore
from src.rag.pipeline import RAGPipeline
from src.evaluation.ragas_evaluator import RagasEvaluator
from src.evaluation.retrieval_metrics import RetrievalMetricsCalculator
from src.evaluation.generation_metrics import GenerationMetricsCalculator
from src.evaluation.performance_tracker import PerformanceTracker


class EvaluationRunner:
    """Orchestrates the full RAG evaluation process."""

    def __init__(
        self,
        pipeline: RAGPipeline,
        vector_store: VectorStore,
        output_dir: str = "reports",
    ):
        """
        Initialize evaluation runner.

        Args:
            pipeline: RAG pipeline to evaluate
            vector_store: Vector store for indexing
            output_dir: Output directory for reports
        """
        self.pipeline = pipeline
        self.vector_store = vector_store
        self.output_dir = output_dir

        # Initialize evaluators
        self.ragas_eval = RagasEvaluator()
        self.retrieval_eval = RetrievalMetricsCalculator()
        self.generation_eval = GenerationMetricsCalculator()
        self.perf_tracker = PerformanceTracker()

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
        logger.info(f"Starting evaluation on {len(samples)} samples...")

        # Index documents
        self._index_documents(samples)

        # Run pipeline
        results = self._run_pipeline(samples)

        # Calculate metrics
        report = self._generate_report(samples, results, top_k)

        # Save report
        self._save_report(report)

        return report

    def _index_documents(self, samples: List[RagSample]) -> None:
        """Index documents from samples."""
        logger.info("Indexing documents...")

        all_docs = []
        for sample in samples:
            for i, context in enumerate(sample.contexts):
                all_docs.append({
                    "id": f"{sample.document_id}_chunk_{i}",
                    "text": context,
                    "metadata": {"sample_id": sample.sample_id, "document_id": sample.document_id},
                })

        self.vector_store.clear()
        self.vector_store.add_documents(all_docs)

        logger.info(f"Indexed {len(all_docs)} document chunks")

    def _run_pipeline(self, samples: List[RagSample]) -> List:
        """Run RAG pipeline on all samples."""
        results = []

        for i, sample in enumerate(samples):
            logger.info(f"Processing {i+1}/{len(samples)}: {sample.sample_id}")

            self.perf_tracker.start("total")
            result = self.pipeline.run(sample.question)
            self.perf_tracker.end("total")

            results.append(result)

        return results

    def _generate_report(self, samples: List, results: List, top_k: int) -> Dict[str, Any]:
        """Generate evaluation report."""
        logger.info("Generating evaluation report...")

        return {
            "run_id": f"eval_{int(time.time())}",
            "timestamp": time.strftime("%Y-%m-%d %H:%M:%S"),
            "num_samples": len(samples),
            "config": {"top_k": top_k},
            "metrics": self._compute_all_metrics(samples, results),
        }

    def _compute_all_metrics(self, samples: List, results: List) -> Dict[str, Any]:
        """Compute all evaluation metrics."""
        return {
            "ragas": self._compute_ragas_metrics(samples, results),
            "retrieval": self._compute_retrieval_metrics(samples, results),
            "generation": self._compute_generation_metrics(samples, results),
            "performance": self.perf_tracker.get_summary(),
        }

    def _compute_ragas_metrics(self, samples: List, results: List) -> Dict:
        """Compute RAGAS metrics."""
        try:
            return self.ragas_eval.evaluate_batch(results, samples)
        except Exception as e:
            logger.error(f"RAGAS evaluation failed: {e}")
            return {}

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
        return self.generation_eval.calculate_batch(
            [r.answer for r in results],
            [s.reference_answer for s in samples],
        )

    def _save_report(self, report: Dict[str, Any]) -> None:
        """Save evaluation report to file."""
        output_path = Path(self.output_dir)
        output_path.mkdir(parents=True, exist_ok=True)

        report_file = output_path / f"evaluation_report_{int(time.time())}.json"
        with open(report_file, "w", encoding="utf-8") as f:
            json.dump(report, f, ensure_ascii=False, indent=2)

        logger.info(f"Report saved to {report_file}")
```

**Step 3: Commit**

```bash
git add src/evaluation/runner.py run_evaluation.py
git commit -m "feat: implement main evaluation runner and update entry point"
```

---

## Task 15: README and Documentation

**Files:**
- Create: `README.md`
- Create: `docs/USAGE.md`
- Create: `.env.example`

**Step 1: Create README**

`README.md`:

```markdown
# RAG Evaluation System

A Python-based evaluation system for Retrieval-Augmented Generation (RAG) systems using CMRC2018 dataset and RAGAS framework.

## Features

- **Dataset Support**: CMRC2018 Chinese reading comprehension dataset with RAG format conversion
- **Vector Stores**: ChromaDB and FAISS support
- **Comprehensive Metrics**:
  - RAGAS metrics (faithfulness, answer relevancy, context precision/recall)
  - Retrieval metrics (P@K, R@K, MRR, NDCG, MAP)
  - Generation metrics (EM, F1, BLEU, ROUGE)
  - Performance metrics (latency, throughput, percentiles)
- **Flexible Pipeline**: Configurable retriever and generator components

## Installation

```bash
# Clone and navigate to project
cd rag-evaluation

# Create virtual environment
python -m venv .venv
source .venv/bin/activate  # On Windows: .venv\Scripts\activate

# Install dependencies
pip install -e .
```

## Configuration

Create a `.env` file:

```bash
cp .env.example .env
```

Edit `.env` with your settings:

```env
OPENAI_API_KEY=your_api_key_here
OPENAI_BASE_URL=https://api.openai.com/v1
LLM_MODEL=gpt-3.5-turbo
EMBEDDING_MODEL=sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2
VECTOR_STORE_TYPE=chroma
```

## Quick Start

```bash
# Download and convert CMRC2018 dataset
python -c "from src.dataset.cmrc2018_loader import CMRC2018Loader; CMRC2018Loader.download()"

# Convert to RAG format
python -c "
from src.dataset.cmrc2018_loader import CMRC2018Loader
from src.dataset.rag_converter import CMRC2018ToRAGConverter
loader = CMRC2018Loader()
data = loader.load()
converter = CMRC2018ToRAGConverter()
samples = converter.convert_dataset(data['validation'])
converter.save_rag_dataset(samples, 'data/processed/rag_dataset.json')
"

# Run evaluation
python run_evaluation.py --dataset-path data/processed/rag_dataset.json --quick-test
```

## Usage

See [docs/USAGE.md](docs/USAGE.md) for detailed usage instructions.

## Project Structure

```
rag-evaluation/
├── data/               # Data directory
│   ├── raw/           # Raw CMRC2018 data
│   ├── processed/     # Converted RAG format
│   └── vectors/       # Vector indices
├── src/
│   ├── dataset/       # Dataset loading and conversion
│   ├── rag/           # RAG pipeline components
│   ├── evaluation/    # Evaluation metrics and runners
│   ├── vector_store/  # Vector store implementations
│   └── config/        # Configuration
├── reports/           # Evaluation reports
└── tests/             # Test files
```

## License

MIT
```

**Step 2: Create usage documentation**

`docs/USAGE.md`:

```markdown
# RAG Evaluation System Usage Guide

## Data Preparation

### Loading CMRC2018

```python
from src.dataset.cmrc2018_loader import CMRC2018Loader

# Load from HuggingFace
loader = CMRC2018Loader()
dataset = loader.load()

# Or download locally
CMRC2018Loader.download(data_path="data/raw/cmrc2018")
```

### Converting to RAG Format

```python
from src.dataset.rag_converter import CMRC2018ToRAGConverter

converter = CMRC2018ToRAGConverter(
    chunk_size=500,
    chunk_overlap=50,
)

# Convert single sample
rag_sample = converter.convert_sample(cmrc2018_sample)

# Convert entire dataset
rag_samples = converter.convert_dataset(dataset["validation"])

# Save/Load
converter.save_rag_dataset(rag_samples, "data/processed/rag_dataset.json")
samples = converter.load_rag_dataset("data/processed/rag_dataset.json")
```

### Splitting Dataset

```python
from src.dataset.splitter import DatasetSplitter

splitter = DatasetSplitter(
    test_size=0.2,
    val_size=0.1,
    stratify_by="document_id",
)

train, val, test = splitter.split(samples)
```

## Running Evaluation

### Command Line

```bash
# Full evaluation
python run_evaluation.py \
    --dataset-path data/processed/rag_dataset.json \
    --output-dir reports \
    --top-k 5

# Quick test (5 samples)
python run_evaluation.py --quick-test

# Verbose mode
python run_evaluation.py --verbose
```

### Python API

```python
from src.vector_store import create_vector_store
from src.rag.retriever import DocumentRetriever
from src.rag.generator import AnswerGenerator
from src.rag.pipeline import RAGPipeline
from src.evaluation.runner import EvaluationRunner

# Setup components
vector_store = create_vector_store()
retriever = DocumentRetriever(vector_store=vector_store, top_k=5)
generator = AnswerGenerator()
pipeline = RAGPipeline(retriever=retriever, generator=generator)

# Run evaluation
runner = EvaluationRunner(pipeline, vector_store)
report = runner.run(samples, top_k=5)

print(report)
```

## Understanding Metrics

### RAGAS Metrics

- **Faithfulness**: Factual consistency of answer with context
- **Answer Relevancy**: Relevance of answer to question
- **Context Precision**: Proportion of retrieved context that is relevant
- **Context Recall**: Ability to retrieve all relevant information

### Retrieval Metrics

- **Precision@K**: Fraction of retrieved docs that are relevant
- **Recall@K**: Fraction of relevant docs that are retrieved
- **MRR**: Mean Reciprocal Rank (1/rank of first relevant)
- **NDCG**: Normalized Discounted Cumulative Gain
- **MAP**: Mean Average Precision

### Generation Metrics

- **Exact Match**: Binary exact match score
- **F1**: Token-level F1 score
- **BLEU**: N-gram overlap score
- **ROUGE**: Recall-oriented overlap score
```

**Step 3: Create .env.example**

`.env.example`:

```env
# LLM Configuration
OPENAI_API_KEY=
OPENAI_BASE_URL=https://api.openai.com/v1
LLM_MODEL=gpt-3.5-turbo
LLM_TEMPERATURE=0.7

# Embedding Configuration
EMBEDDING_MODEL=sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2
EMBEDDING_DEVICE=cpu

# Vector Store Configuration
VECTOR_STORE_TYPE=chroma
CHROMA_PERSIST_DIRECTORY=data/vectors/chroma
FAISS_INDEX_PATH=data/vectors/faiss.index

# Retrieval Configuration
RETRIEVAL_TOP_K=5
RETRIEVAL_THRESHOLD=0.0

# Evaluation Configuration
DATASET_PATH=data/raw/cmrc2018
PROCESSED_DATA_PATH=data/processed/rag_dataset.json
TEST_SPLIT_SIZE=0.2
BATCH_SIZE=10

# Report Configuration
REPORT_OUTPUT_DIR=reports
```

**Step 4: Commit**

```bash
git add README.md docs/USAGE.md .env.example
git commit -m "docs: add README, usage guide, and example configuration"
```

---

## Task 16: Final Integration and Testing

**Files:**
- Update: `run_evaluation.py` (fix import issue)
- Test: Full integration test

**Step 1: Fix import in run_evaluation.py**

The `run_evaluation.py` file needs to import `time`:

```python
import time
```

Add this after the `json` import.

**Step 2: Run full test suite**

```bash
pytest tests/ -v
```

**Step 3: Run formatting**

```bash
ruff check src/ tests/
ruff format src/ tests/
```

**Step 4: Final commit**

```bash
git add -A
git commit -m "chore: final integration and formatting"
```

---

## Summary

This plan implements a complete RAG evaluation system with:

1. **Project setup**: Python package structure with dependencies
2. **Dataset module**: CMRC2018 loading, RAG format conversion, data splitting
3. **Vector store**: ChromaDB and FAISS implementations
4. **RAG pipeline**: Retrieval and generation components
5. **Evaluation metrics**: RAGAS, retrieval, generation, and performance metrics
6. **Main runner**: Command-line interface for running evaluations
7. **Documentation**: README and usage guide

Total: ~16 tasks with ~80 steps following TDD principles.
