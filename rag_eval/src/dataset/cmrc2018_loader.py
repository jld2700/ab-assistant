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
from typing import Optional, Dict, Any, List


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
            try:
                dataset = load_dataset(
                    "cmrc2018", cache_dir=self.cache_dir, trust_remote_code=True
                )
                logger.info(
                    f"Loaded CMRC2018: {len(dataset['train'])} train, "
                    f"{len(dataset['validation'])} val"
                )
                return dataset
            except Exception as e:
                logger.warning(f"Failed to load from HuggingFace: {e}")
                logger.info("Falling back to local files...")
                self.use_huggingface = False
                return self._load_from_local()
        else:
            logger.info(f"Loading CMRC2018 from local path: {self.data_path}")
            return self._load_from_local()

    def _load_from_local(self) -> DatasetDict:
        """Load CMRC2018 from local files."""
        from datasets import Dataset
        import json

        data_path = Path(self.data_path)
        splits = {}

        for split in ["train", "validation", "test"]:
            # Try different file extensions
            for ext in [".json", ".jsonl"]:
                split_file = data_path / f"{split}{ext}"
                if split_file.exists():
                    with open(split_file, "r", encoding="utf-8") as f:
                        if ext == ".jsonl":
                            data = [json.loads(line) for line in f]
                        else:
                            data = json.load(f)
                        splits[split] = Dataset.from_list(data)
                    break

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
                "avg_context_length": sum(
                    len(s.get("context", "")) for s in split_data
                ) / len(split_data),
                "avg_question_length": sum(
                    len(s.get("question", "")) for s in split_data
                ) / len(split_data),
            }

        return stats

    @staticmethod
    def download(data_path: str = "data/raw/cmrc2018"):
        """
        Download CMRC2018 dataset from HuggingFace.

        Args:
            data_path: Directory to save the dataset
        """
        from datasets import load_dataset

        logger.info(f"Downloading CMRC2018 to {data_path}...")
        Path(data_path).mkdir(parents=True, exist_ok=True)

        dataset = load_dataset("cmrc2018", trust_remote_code=True)

        # Save to disk
        dataset.save_to_disk(data_path)
        logger.info(f"CMRC2018 downloaded to {data_path}")
