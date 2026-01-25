# -*- coding: utf-8 -*-
"""
CMRC2018 数据集加载器

CMRC2018 数据集格式：
{
  "data": [
    {
      "title": "文章标题",
      "paragraphs": [
        {
          "context": "段落文本内容...",
          "qas": [
            {
              "id": "问题唯一标识",
              "question": "问题文本",
              "answers": [
                {
                  "text": "答案文本",
                  "answer_start": 答案在context中的起始字符位置
                }
              ]
            }
          ]
        }
      ]
    }
  ]
}
"""

import json
from pathlib import Path
from typing import List, Dict, Any, Optional
from dataclasses import dataclass, field

from datasets import load_dataset
from loguru import logger


@dataclass
class CMRC2018Sample:
    """CMRC2018 样本"""
    id: str
    context: str
    question: str
    answers: List[str]
    answer_starts: List[int]

    def to_dict(self) -> Dict[str, Any]:
        return {
            'id': self.id,
            'context': self.context,
            'question': self.question,
            'answers': self.answers,
            'answer_starts': self.answer_starts
        }


class CMRC2018Loader:
    """CMRC2018 数据集加载器"""

    def __init__(
        self,
        dataset_path: Optional[str] = None,
        split: str = 'validation',
        max_samples: Optional[int] = None,
        use_huggingface: bool = True
    ):
        """
        初始化 CMRC2018 加载器

        Args:
            dataset_path: 本地数据集路径，如果为 None 则从 HuggingFace 加载
            split: 数据集划分 ('train', 'validation', 'test')
            max_samples: 最大样本数，用于快速测试
            use_huggingface: 是否使用 HuggingFace datasets 库加载
        """
        self.dataset_path = dataset_path
        self.split = split
        self.max_samples = max_samples
        self.use_huggingface = use_huggingface
        self._samples: Optional[List[CMRC2018Sample]] = None

    def load(self) -> List[CMRC2018Sample]:
        """加载数据集"""
        if self._samples is not None:
            return self._samples

        logger.info(f"正在加载 CMRC2018 数据集 ({self.split} split)...")

        if self.use_huggingface:
            self._samples = self._load_from_huggingface()
        else:
            self._samples = self._load_from_local()

        if self.max_samples:
            self._samples = self._samples[:self.max_samples]
            logger.info(f"已限制样本数为: {self.max_samples}")

        logger.info(f"加载完成，共 {len(self._samples)} 个样本")
        return self._samples

    def _load_from_huggingface(self) -> List[CMRC2018Sample]:
        """从 HuggingFace 加载数据集"""
        try:
            # CMRC2018 在 HuggingFace 上的路径
            dataset = load_dataset('cmrc2018', split=self.split)

            samples = []
            for item in dataset:
                # CMRC2018 的数据格式
                answers = item['answers']['text']
                answer_starts = item['answers']['answer_start']

                sample = CMRC2018Sample(
                    id=item['id'],
                    context=item['context'],
                    question=item['question'],
                    answers=answers,
                    answer_starts=answer_starts
                )
                samples.append(sample)

            return samples

        except Exception as e:
            logger.warning(f"从 HuggingFace 加载失败: {e}，尝试使用别名...")
            # 尝试使用别名
            try:
                dataset = load_dataset('erhwenkuo/squad-cmrc2018-zhtw', split=self.split)
                samples = []
                for item in dataset:
                    answers = item['answers']['text']
                    answer_starts = item['answers']['answer_start']

                    sample = CMRC2018Sample(
                        id=item['id'],
                        context=item['context'],
                        question=item['question'],
                        answers=answers,
                        answer_starts=answer_starts
                    )
                    samples.append(sample)
                return samples
            except Exception as e2:
                logger.error(f"所有加载方式都失败了: {e2}")
                raise

    def _load_from_local(self) -> List[CMRC2018Sample]:
        """从本地文件加载数据集"""
        if not self.dataset_path:
            raise ValueError("必须提供 dataset_path 参数")

        path = Path(self.dataset_path)

        # 尝试不同的文件名
        possible_files = [
            path / f'cmrc2018_{self.split}.json',
            path / f'cmrc2018_{self.split}.jsonl',
            path / f'{self.split}.json',
        ]

        file_path = None
        for f in possible_files:
            if f.exists():
                file_path = f
                break

        if not file_path:
            raise FileNotFoundError(
                f"找不到 CMRC2018 {self.split} 数据文件。"
                f"尝试的路径: {possible_files}"
            )

        logger.info(f"从本地文件加载: {file_path}")

        with open(file_path, 'r', encoding='utf-8') as f:
            data = json.load(f)

        samples = []
        for article in data.get('data', []):
            title = article.get('title', '')
            for paragraph in article.get('paragraphs', []):
                context = paragraph.get('context', '')
                for qa in paragraph.get('qas', []):
                    answers_list = qa.get('answers', [])
                    answers = [a.get('text', '') for a in answers_list]
                    answer_starts = [a.get('answer_start', -1) for a in answers_list]

                    sample = CMRC2018Sample(
                        id=qa.get('id', ''),
                        context=context,
                        question=qa.get('question', ''),
                        answers=answers,
                        answer_starts=answer_starts
                    )
                    samples.append(sample)

        return samples

    def get_samples(self) -> List[CMRC2018Sample]:
        """获取所有样本"""
        if self._samples is None:
            self.load()
        return self._samples

    def __len__(self) -> int:
        """返回样本数量"""
        if self._samples is None:
            self.load()
        return len(self._samples)

    def __getitem__(self, idx: int) -> CMRC2018Sample:
        """按索引获取样本"""
        if self._samples is None:
            self.load()
        return self._samples[idx]


# 便捷函数
def load_cmrc2018(
    split: str = 'validation',
    max_samples: Optional[int] = None,
    dataset_path: Optional[str] = None
) -> List[CMRC2018Sample]:
    """
    加载 CMRC2018 数据集的便捷函数

    Args:
        split: 数据集划分
        max_samples: 最大样本数
        dataset_path: 本地数据集路径

    Returns:
        CMRC2018Sample 列表
    """
    loader = CMRC2018Loader(
        split=split,
        max_samples=max_samples,
        dataset_path=dataset_path
    )
    return loader.load()


if __name__ == '__main__':
    # 测试代码
    logger.info("测试 CMRC2018 加载器...")

    # 加载少量样本进行测试
    samples = load_cmrc2018(split='validation', max_samples=5)

    for i, sample in enumerate(samples):
        print(f"\n=== 样本 {i + 1} ===")
        print(f"ID: {sample.id}")
        print(f"问题: {sample.question}")
        print(f"答案: {sample.answers}")
        print(f"上下文 (前200字符): {sample.context[:200]}...")
