#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
RAGas中文评测数据集生成器
基于RAGas框架自动生成中文RAG系统的评测数据集

使用方法:
    python generate_chinese_rag_dataset.py --docs_dir ./chinese_books --output ./rag_dataset.json

支持文档格式:
    - txt: 纯文本文件（默认支持）
    - pdf: PDF文档（需安装 pypdf: pip install pypdf）

支持LLM提供商:
    - openai: 使用OpenAI GPT模型（需设置 OPENAI_API_KEY）
    - dashscope: 使用阿里云通义千问（需设置 DASHSCOPE_API_KEY）
    - siliconflow: 使用SiliconFlow GLM-4.1V-9B-Thinking（需设置 SILICONFLOW_API_KEY）

依赖安装:
    pip install ragas langchain langchain-community langchain-openai
    pip install jieba zhconv pandas numpy
    pip install pypdf  # 可选，用于PDF解析
"""

import os
import sys
import json
import re
import argparse
import time
from datetime import datetime
from pathlib import Path
from typing import List, Dict, Any
import pandas as pd

# 检查依赖
# 检查 langchain 相关依赖
try:
    from langchain_core.documents import Document
except ImportError:
    try:
        from langchain.docstore.document import Document
    except ImportError:
        print("❌ 缺少 langchain 依赖")
        sys.exit(1)

# 检查 ragas 相关依赖
RAGAS_VERSION = "unknown"
try:
    from ragas.testset import TestsetGenerator
    from ragas.testset.evolutions import simple, reasoning, multi_context
    RAGAS_VERSION = "0.3.x"
except ImportError:
    try:
        from ragas.testset.synthesizers.generate import TestsetGenerator
        from ragas.llms import LangchainLLMWrapper
        from ragas.embeddings import LangchainEmbeddingsWrapper
        RAGAS_VERSION = "0.4.x"
    except ImportError as e:
        import traceback
        # print(f"❌ error: {e}")
        traceback.print_exc()
        sys.exit(1)

    try:
        from langchain_text_splitters import RecursiveCharacterTextSplitter
    except ImportError:
        try:
            from langchain.text_splitter import RecursiveCharacterTextSplitter
        except ImportError as e:
            print(f"❌ 缺少必要的依赖: {e}")
            print("请运行: pip install langchain-text-splitters")
            sys.exit(1)

except ImportError as e:
    print(f"❌ 缺少必要的依赖: {e}")
    print("请运行: pip install langchain langchain-community")
    sys.exit(1)

# 检查PDF解析依赖（可选）
PDF_LOADERS_AVAILABLE = False
PDF_LOADER_CLASS = None

try:
    from langchain_community.document_loaders import PyPDFLoader
    PDF_LOADERS_AVAILABLE = True
    PDF_LOADER_CLASS = PyPDFLoader
except ImportError:
    try:
        from langchain_community.document_loaders import PDFLoader
        PDF_LOADERS_AVAILABLE = True
        PDF_LOADER_CLASS = PDFLoader
    except ImportError:
        print("⚠️  未安装PDF解析库（pypdf），仅支持txt文件")
        print("   如需支持PDF，请运行: pip install pypdf")

# 导入文档加载器
try:
    from langchain_community.document_loaders import TextLoader, DirectoryLoader
except ImportError:
    print("❌ 缺少 langchain-community 依赖")
    print("请运行: pip install langchain-community")
    sys.exit(1)

try:
    from ragas.testset import TestsetGenerator
    from ragas.testset.evolutions import simple, reasoning, multi_context
    RAGAS_VERSION = "0.3.x"
except ImportError:
    try:
        from ragas.testset.synthesizers.generate import TestsetGenerator
        from ragas.llms import LangchainLLMWrapper
        from ragas.embeddings import LangchainEmbeddingsWrapper
        RAGAS_VERSION = "0.4.x"
    except ImportError as e:
        print(f"❌ 缺少依赖: {e}")
        sys.exit(1)

try:
    import jieba
except ImportError:
    print("❌ 缺少jieba分词库")
    print("请运行: pip install jieba")
    sys.exit(1)


class ChineseDocumentProcessor:
    """中文文档处理器"""

    def __init__(self, chunk_size=800, chunk_overlap=100):
        """
        初始化中文文档处理器

        Args:
            chunk_size: 分块大小（中文字符数）
            chunk_overlap: 分块重叠大小（中文字符数）
        """
        # 中文友好的分隔符
        self.chinese_separators = [
            "\n\n=== 第.*回 ===\n\n",  # 章节标题
            "\n\n",                     # 段落间
            "\n",                       # 行间
            "。\n",                     # 句末换行
            "。",                       # 句号
            "！",                       # 感叹号
            "？",                       # 问号
            "；",                       # 分号
            "，",                       # 逗号
        ]

        # 针对中文优化的分块器
        self.text_splitter = RecursiveCharacterTextSplitter(
            chunk_size=chunk_size,
            chunk_overlap=chunk_overlap,
            separators=self.chinese_separators,
            length_function=len  # 使用字符长度而不是token数
        )

    def load_chinese_documents(self, directory_path: str) -> List[Document]:
        """
        加载中文文档

        Args:
            directory_path: 文档目录路径或单个文件路径

        Returns:
            文档列表
        """
        print(f"📖 正在加载文档: {directory_path}")

        if not os.path.exists(directory_path):
            raise FileNotFoundError(f"路径不存在: {directory_path}")

        documents = []

        # 判断是文件还是目录
        is_file = os.path.isfile(directory_path)
        is_dir = os.path.isdir(directory_path)

        if is_file:
            file_ext = directory_path.lower().split('.')[-1]
            print(f"   检测到文件类型: {file_ext}")

            if file_ext == 'pdf' and PDF_LOADERS_AVAILABLE:
                try:
                    pdf_loader = PDF_LOADER_CLASS(directory_path)
                    pdf_docs = pdf_loader.load()
                    documents.extend(pdf_docs)
                    print(f"   ✅ 加载了 {len(pdf_docs)} 个PDF文档")
                except Exception as e:
                    print(f"   ⚠️  PDF加载出错: {e}")
            elif file_ext == 'txt':
                try:
                    txt_loader = TextLoader(directory_path, encoding='utf-8')
                    txt_docs = txt_loader.load()
                    documents.extend(txt_docs)
                    print(f"   ✅ 加载了 {len(txt_docs)} 个TXT文档")
                except Exception as e:
                    print(f"   ⚠️  TXT加载出错: {e}")
            else:
                print(f"   ⚠️  不支持的文件格式: .{file_ext}")

        elif is_dir:
            if PDF_LOADERS_AVAILABLE:
                try:
                    pdf_loader = DirectoryLoader(
                        directory_path,
                        glob="**/*.pdf",
                        loader_cls=PDF_LOADER_CLASS
                    )
                    pdf_docs = pdf_loader.load()
                    documents.extend(pdf_docs)
                    print(f"   ✅ 加载了 {len(pdf_docs)} 个PDF文档")
                except Exception as e:
                    print(f"   ⚠️  PDF加载出错: {e}")

            try:
                txt_loader = DirectoryLoader(
                    directory_path,
                    glob="**/*.txt",
                    loader_cls=TextLoader,
                    loader_kwargs={'encoding': 'utf-8'}
                )
                txt_docs = txt_loader.load()
                documents.extend(txt_docs)
                print(f"   ✅ 加载了 {len(txt_docs)} 个TXT文档")
            except Exception as e:
                print(f"   ⚠️  TXT加载出错: {e}")

        else:
            print(f"❌ 错误: 路径既不是文件也不是目录: {directory_path}")
            raise FileNotFoundError(f"路径无效: {directory_path}")

        if not documents:
            print("❌ 错误: 没有找到任何文档")
            raise FileNotFoundError(f"在 {directory_path} 中未找到支持的文件格式（.txt, .pdf）")

        for i, doc in enumerate(documents):
            source_file = doc.metadata.get('source', 'unknown')
            file_type = source_file.split('.')[-1] if '.' in source_file else 'unknown'

            doc.metadata.update({
                'doc_id': f"doc_{i}",
                'language': 'zh',
                'char_count': len(doc.page_content),
                'word_count': len(jieba.lcut(doc.page_content)),
                'source_file': source_file,
                'file_type': file_type
            })

        print(f"   ✅ 总共加载了 {len(documents)} 个文档")
        return documents

    def preprocess_chinese_text(self, text: str) -> str:
        """
        中文文本预处理

        Args:
            text: 原始文本

        Returns:
            清理后的文本
        """
        # 1. 规范化空白字符
        text = re.sub(r'\s+', ' ', text)
        text = text.strip()

        # 2. 清理过多的空行
        text = re.sub(r'\n{3,}', '\n\n', text)

        return text

    def split_documents(self, documents: List[Document]) -> List[Dict[str, Any]]:
        """
        智能分块

        Args:
            documents: 文档列表

        Returns:
            分块列表
        """
        print(f"✂️  正在进行文档分块...")

        chunks = []

        for doc in documents:
            # 预处理
            cleaned_content = self.preprocess_chinese_text(doc.page_content)

            # 分块
            doc_chunks = self.text_splitter.split_text(cleaned_content)

            for i, chunk in enumerate(doc_chunks):
                # 创建元数据
                chunk_metadata = doc.metadata.copy()
                chunk_metadata.update({
                    'chunk_id': f"{doc.metadata['doc_id']}_chunk_{i}",
                    'chunk_index': i,
                    'total_chunks': len(doc_chunks),
                    'char_count': len(chunk),
                    'word_count': len(jieba.lcut(chunk))
                })

                chunks.append({
                    'page_content': chunk,
                    'metadata': chunk_metadata
                })

        print(f"   ✅ 生成了 {len(chunks)} 个文档块")
        return chunks


class ChineseRAGasGenerator:
    """中文RAGas评测数据集生成器"""

    def __init__(self, llm_provider="siliconflow"):
        """
        初始化生成器

        Args:
            llm_provider: LLM提供商 ("openai", "dashscope" 或 "siliconflow")
        """
        self.llm_provider = llm_provider
        self.generator = self._initialize_generator()
        print(f"✅ 使用 {llm_provider} LLM提供商")

    def _initialize_generator(self):
        """初始化RAGas生成器"""

        if self.llm_provider == "openai":
            try:
                from langchain_openai import ChatOpenAI, OpenAIEmbeddings

                api_key = os.environ.get("OPENAI_API_KEY")
                if not api_key:
                    raise ValueError("请设置环境变量 OPENAI_API_KEY")

                llm = ChatOpenAI(
                    model="gpt-3.5-turbo-16k",
                    temperature=0.7,
                    request_timeout=60
                )
                embeddings = OpenAIEmbeddings(model="text-embedding-ada-002")

            except ImportError as e:
                print(f"❌ 缺少OpenAI依赖: {e}")
                print("请运行: pip install langchain-openai")
                sys.exit(1)

        elif self.llm_provider == "dashscope":
            try:
                from langchain_community.llms import Tongyi
                from langchain_community.embeddings import DashScopeEmbeddings

                api_key = os.environ.get("DASHSCOPE_API_KEY")
                if not api_key:
                    raise ValueError("请设置环境变量 DASHSCOPE_API_KEY")

                llm = Tongyi(
                    model="qwen-turbo",
                    temperature=0.7,
                    dashscope_api_key=api_key
                )
                embeddings = DashScopeEmbeddings(
                    model="text-embedding-v1",
                    dashscope_api_key=api_key
                )

            except ImportError as e:
                print(f"❌ 缺少DashScope依赖: {e}")
                print("请运行: pip install langchain-community")
                sys.exit(1)

        elif self.llm_provider == "siliconflow":
            try:
                from langchain_openai import ChatOpenAI, OpenAIEmbeddings

                api_key = "sk-oyqqffxtmqmqneunhverxnsrcxafhdhmzwlaiqjhbgpabvtt"
                if not api_key:
                    raise ValueError("请设置环境变量 SILICONFLOW_API_KEY")

                llm = ChatOpenAI(
                    model="Qwen/Qwen2.5-72B-Instruct",  # 使用更快的模型
                    temperature=0.3,  # 降低温度以提高输出格式稳定性
                    request_timeout=300,
                    max_retries=3,
                    openai_api_key=api_key,
                    openai_api_base="https://api.siliconflow.cn/v1"
                )
                embeddings = OpenAIEmbeddings(
                    model="BAAI/bge-large-zh-v1.5",
                    openai_api_key=api_key,
                    openai_api_base="https://api.siliconflow.cn/v1"
                )

            except ImportError as e:
                print(f"❌ 缺少OpenAI依赖: {e}")
                print("请运行: pip install langchain-openai")
                sys.exit(1)

        else:
            raise ValueError(f"不支持的LLM提供商: {self.llm_provider}")

        # 判断ragas版本并使用对应的API
        if RAGAS_VERSION == "0.3.x":
            return TestsetGenerator.with_langchain_model(
                llm=llm,
                embeddings=embeddings
            )
        else:
            # ragas 0.4.x - from_langchain 会自动包装 LLM
            # 直接传递原生 langchain LLM，不要预先包装
            import warnings
            warnings.filterwarnings("ignore", category=DeprecationWarning)

            # from_langchain 会自动包装 LLM 和 embeddings
            return TestsetGenerator.from_langchain(
                llm=llm,
                embedding_model=embeddings
            )

    def generate_chinese_testset(self, chunks: List[Dict], test_size: int,
                             question_distribution: Dict[str, float] = None):
        """
        生成中文测试集

        Args:
            chunks: 文档块列表
            test_size: 测试集大小
            question_distribution: 问题类型分布

        Returns:
            测试集
        """
        if question_distribution is None:
            question_distribution = {
                "simple": 0.4,        # 40% 简单事实问答
                "reasoning": 0.35,     # 35% 推理问答
                "multi_context": 0.25  # 25% 多上下文问答
            }

        # ragas 0.4.x 需要元组列表格式而不是字典
        query_distribution = list(question_distribution.items())

        print(f"\n🧪 开始生成中文测试集...")
        print(f"   目标数量: {test_size}")
        print(f"   问题类型分布: {question_distribution}")

        # 限制chunks数量以节省成本
        max_chunks = min(100, len(chunks))
        selected_chunks = chunks[:max_chunks]
        print(f"   使用前 {max_chunks} 个文档块")

        # 转换为LangChain文档格式
        langchain_docs = []
        for chunk in selected_chunks:
            doc = Document(
                page_content=chunk['page_content'],
                metadata=chunk['metadata']
            )
            langchain_docs.append(doc)

        # 生成测试集
        print("   正在调用LLM生成问题...")
        start_time = time.time()

        if RAGAS_VERSION == "0.3.x":
            from ragas.testset.evolutions import simple, reasoning, multi_context
            testset = self.generator.generate_with_langchain_docs(
                documents=langchain_docs,
                test_size=test_size,
                distributions=question_distribution,
                question_type=["question_answer", "summarization", "find_specific"]
            )
        else:
            # 使用 generate_with_chunks 而不是 generate_with_langchain_docs
            # 这样可以避免 HeadlinesExtractor 对中文文本的处理问题
            chunk_texts = [chunk['page_content'] for chunk in selected_chunks]
            testset = self.generator.generate_with_chunks(
                chunks=chunk_texts,
                testset_size=test_size,
                # query_distribution 留空使用默认值
                raise_exceptions=False  # 跳过错误继续处理
            )

        elapsed_time = time.time() - start_time
        print(f"   ✅ 生成完成，耗时: {elapsed_time:.1f}秒")

        return testset

    def _classify_question_type(self, question: str) -> str:
        """
        分类问题类型

        Args:
            question: 问题文本

        Returns:
            问题类型
        """
        question_lower = question.lower()

        if any(word in question_lower for word in ["什么", "是谁", "哪个", "何时", "何地", "谁"]):
            return "factual"
        elif any(word in question_lower for word in ["为什么", "如何", "怎么", "怎样", "为什么"]):
            return "reasoning"
        elif any(word in question_lower for word in ["比较", "对比", "区别", "差异", "相同"]):
            return "comparison"
        else:
            return "general"

    def _estimate_difficulty(self, question: str, contexts: List) -> str:
        """
        估计问题难度

        Args:
            question: 问题文本
            contexts: 上下文列表

        Returns:
            难度等级
        """
        question_length = len(question)
        context_count = len(contexts)

        if question_length < 20 and context_count <= 2:
            return "easy"
        elif question_length < 50 and context_count <= 3:
            return "medium"
        else:
            return "hard"

    def format_testset_to_chinese(self, testset) -> List[Dict]:
        """
        格式化测试集为中文友好格式

        Args:
            testset: 原始测试集

        Returns:
            格式化后的测试集
        """
        formatted_data = []

        for i, sample in enumerate(testset):
            # TestsetSample 包含 eval_sample
            eval_sample = sample.eval_sample

            # ragas 0.4.x 的 SingleTurnSample 使用不同的字段名
            question = getattr(eval_sample, 'user_input', '')
            # contexts 可能在 reference_contexts 或 retrieved_contexts
            contexts = getattr(eval_sample, 'reference_contexts', None) or getattr(eval_sample, 'retrieved_contexts', [])
            ground_truth = getattr(eval_sample, 'response', '') or getattr(eval_sample, 'reference', '')

            # 转换 contexts 为列表格式
            if hasattr(contexts, '__iter__') and not isinstance(contexts, str):
                contexts = [str(c) for c in contexts]
            else:
                contexts = [str(contexts)] if contexts else []

            # 生成问答对
            qa_pair = {
                "question_id": f"qa_{i:04d}",
                "question": question,
                "ground_truth": ground_truth,
                "contexts": contexts if isinstance(contexts, list) else list(contexts) if contexts else [],
                "context_count": len(contexts) if contexts else 0,
                "metadata": {
                    "generated_at": datetime.now().isoformat(),
                    "question_type": self._classify_question_type(question),
                    "difficulty": self._estimate_difficulty(question, contexts),
                    "language": "zh"
                }
            }

            formatted_data.append(qa_pair)

        return formatted_data

    def save_testset(self, testset, output_path: str) -> Dict:
        """
        保存测试集

        Args:
            testset: 测试集
            output_path: 输出路径

        Returns:
            完整的数据集信息
        """
        print(f"\n💾 正在保存测试集到: {output_path}")

        # 格式化数据
        formatted_data = self.format_testset_to_chinese(testset)

        # 添加数据集信息
        dataset_info = {
            "dataset_name": "Chinese_RAG_Testset",
            "version": "1.0.0",
            "description": "使用RAGas生成的中文RAG评测数据集",
            "generator": "RAGas",
            "created_at": datetime.now().isoformat(),
            "statistics": {
                "total_samples": len(formatted_data),
                "question_types": {},
                "difficulty_distribution": {},
                "avg_contexts_per_question": sum(d["context_count"] for d in formatted_data) / len(formatted_data)
            }
        }

        # 统计信息
        for sample in formatted_data:
            qtype = sample["metadata"]["question_type"]
            difficulty = sample["metadata"]["difficulty"]

            dataset_info["statistics"]["question_types"][qtype] = \
                dataset_info["statistics"]["question_types"].get(qtype, 0) + 1
            dataset_info["statistics"]["difficulty_distribution"][difficulty] = \
                dataset_info["statistics"]["difficulty_distribution"].get(difficulty, 0) + 1

        # 保存完整数据集
        complete_dataset = {
            "dataset_info": dataset_info,
            "test_samples": formatted_data
        }

        # 确保输出目录存在
        os.makedirs(os.path.dirname(output_path) if os.path.dirname(output_path) else ".", exist_ok=True)

        with open(output_path, 'w', encoding='utf-8') as f:
            json.dump(complete_dataset, f, ensure_ascii=False, indent=2)

        print(f"   ✅ 测试集已保存到: {output_path}")
        print(f"   📝 包含 {len(formatted_data)} 个问答对")

        return complete_dataset

    def generate_dataset_report(self, dataset: Dict, report_path: str):
        """
        生成数据集统计报告

        Args:
            dataset: 数据集信息
            report_path: 报告输出路径
        """
        html_content = f"""
<!DOCTYPE html>
<html>
<head>
    <meta charset="utf-8">
    <title>中文RAG数据集报告</title>
    <style>
        body {{ font-family: 'Microsoft YaHei', Arial, sans-serif; margin: 20px; background: #f5f5f5; }}
        .container {{ max-width: 1200px; margin: 0 auto; background: white; padding: 30px; border-radius: 10px; box-shadow: 0 2px 10px rgba(0,0,0,0.1); }}
        .header {{ background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 20px; border-radius: 10px; margin-bottom: 30px; }}
        .stats {{ display: flex; flex-wrap: wrap; gap: 20px; margin: 20px 0; }}
        .stat-box {{ background: #e8f4fd; padding: 20px; border-radius: 8px; flex: 1; min-width: 200px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); }}
        .stat-box h3 {{ margin: 0 0 10px 0; color: #333; }}
        .stat-box p {{ font-size: 24px; font-weight: bold; color: #667eea; margin: 0; }}
        table {{ border-collapse: collapse; width: 100%; margin: 20px 0; }}
        th, td {{ border: 1px solid #ddd; padding: 12px; text-align: left; }}
        th {{ background-color: #f2f2f2; font-weight: bold; }}
        tr:hover {{ background-color: #f5f5f5; }}
        .section {{ margin: 30px 0; }}
        .section h2 {{ color: #333; border-bottom: 3px solid #667eea; padding-bottom: 10px; }}
    </style>
</head>
<body>
    <div class="container">
        <div class="header">
            <h1>🚀 中文RAG评测数据集报告</h1>
            <p><strong>📁 数据集名称:</strong> {dataset['dataset_info']['dataset_name']}</p>
            <p><strong>🏷️ 版本:</strong> {dataset['dataset_info']['version']}</p>
            <p><strong>⏰ 生成时间:</strong> {dataset['dataset_info']['created_at']}</p>
            <p><strong>🔧 生成工具:</strong> {dataset['dataset_info']['generator']}</p>
        </div>

        <div class="section">
            <h2>📊 基本统计</h2>
            <div class="stats">
                <div class="stat-box">
                    <h3>总样本数</h3>
                    <p>{dataset['dataset_info']['statistics']['total_samples']}</p>
                </div>
                <div class="stat-box">
                    <h3>平均上下文数</h3>
                    <p>{dataset['dataset_info']['statistics']['avg_contexts_per_question']:.1f}</p>
                </div>
            </div>
        </div>

        <div class="section">
            <h2>❓ 问题类型分布</h2>
            <table>
                <tr><th>类型</th><th>数量</th><th>占比</th></tr>
"""

        total_samples = dataset['dataset_info']['statistics']['total_samples']
        for qtype, count in dataset['dataset_info']['statistics']['question_types'].items():
            percentage = (count / total_samples) * 100
            html_content += f"<tr><td>{qtype}</td><td>{count}</td><td>{percentage:.1f}%</td></tr>"

        html_content += """
            </table>
        </div>

        <div class="section">
            <h2>📈 难度分布</h2>
            <table>
                <tr><th>难度</th><th>数量</th><th>占比</th></tr>
"""

        for difficulty, count in dataset['dataset_info']['statistics']['difficulty_distribution'].items():
            percentage = (count / total_samples) * 100
            html_content += f"<tr><td>{difficulty}</td><td>{count}</td><td>{percentage:.1f}%</td></tr>"

        html_content += """
            </table>
        </div>

        <div class="section">
            <h2>📝 数据样本示例</h2>
            <table>
                <tr><th>问题ID</th><th>问题</th><th>难度</th><th>类型</th></tr>
"""

        # 显示前5个样本
        for sample in dataset['test_samples'][:5]:
            html_content += f"""
                <tr>
                    <td>{sample['question_id']}</td>
                    <td>{sample['question'][:100]}...</td>
                    <td>{sample['metadata']['difficulty']}</td>
                    <td>{sample['metadata']['question_type']}</td>
                </tr>
"""

        html_content += """
            </table>
        </div>
    </div>
</body>
</html>
"""

        # 保存报告
        with open(report_path, 'w', encoding='utf-8') as f:
            f.write(html_content)

        print(f"   📊 统计报告已保存到: {report_path}")


def build_complete_chinese_rag_dataset(docs_directory: str, output_path: str,
                                      test_size: int = 50, chunk_size: int = 800,
                                      llm_provider: str = "siliconflow"):
    """
    完整的中文RAG数据集构建流程

    Args:
        docs_directory: 文档目录
        output_path: 输出文件路径
        test_size: 测试集大小
        chunk_size: 分块大小
        llm_provider: LLM提供商
    """

    print("=" * 70)
    print("🚀 开始构建中文RAG评测数据集")
    print("=" * 70)

    # 步骤1: 加载和预处理文档
    print(f"\n{'='*70}")
    print("📖 步骤1: 加载中文文档")
    print("=" * 70)

    processor = ChineseDocumentProcessor(chunk_size=chunk_size)
    documents = processor.load_chinese_documents(docs_directory)

    if not documents:
        print("❌ 错误: 没有找到任何文档")
        print(f"   请在 {docs_directory} 目录下放置中文txt文件")
        return None

    # 步骤2: 文档分块
    print(f"\n{'='*70}")
    print("✂️  步骤2: 智能分块")
    print("=" * 70)

    chunks = processor.split_documents(documents)

    if not chunks:
        print("❌ 错误: 分块后没有生成任何文档块")
        return None

    # 步骤3: 生成测试集
    print(f"\n{'='*70}")
    print("🧪 步骤3: 生成测试集")
    print("=" * 70)

    generator = ChineseRAGasGenerator(llm_provider=llm_provider)

    testset = generator.generate_chinese_testset(
        chunks=chunks,
        test_size=test_size,
        question_distribution={
            "simple": 0.4,
            "reasoning": 0.35,
            "multi_context": 0.25
        }
    )

    if not testset:
        print("❌ 错误: 测试集生成失败")
        return None

    # 步骤4: 保存数据集
    print(f"\n{'='*70}")
    print("💾 步骤4: 保存数据集")
    print("=" * 70)

    dataset = generator.save_testset(testset, output_path)

    if not dataset:
        print("❌ 错误: 数据集保存失败")
        return None

    # 步骤5: 生成统计报告
    print(f"\n{'='*70}")
    print("📊 步骤5: 生成统计报告")
    print("=" * 70)

    report_path = output_path.replace('.json', '_report.html')
    generator.generate_dataset_report(dataset, report_path)

    # 完成
    print(f"\n{'='*70}")
    print("🎉 中文RAG评测数据集构建完成!")
    print("=" * 70)
    print(f"\n📁 输出文件:")
    print(f"   - 数据集: {output_path}")
    print(f"   - 统计报告: {report_path}")

    # 显示统计信息
    print(f"\n📊 数据集统计:")
    print(f"   📝 总样本数: {dataset['dataset_info']['statistics']['total_samples']}")
    print(f"   🔤 平均上下文数: {dataset['dataset_info']['statistics']['avg_contexts_per_question']:.1f}")

    print(f"\n❓ 问题类型分布:")
    for qtype, count in dataset['dataset_info']['statistics']['question_types'].items():
        percentage = (count / dataset['dataset_info']['statistics']['total_samples']) * 100
        print(f"   - {qtype}: {count} ({percentage:.1f}%)")

    print(f"\n📈 难度分布:")
    for difficulty, count in dataset['dataset_info']['statistics']['difficulty_distribution'].items():
        percentage = (count / dataset['dataset_info']['statistics']['total_samples']) * 100
        print(f"   - {difficulty}: {count} ({percentage:.1f}%)")

    print(f"\n{'='*70}\n")

    return dataset


def main():
    """主函数"""
    parser = argparse.ArgumentParser(
        description='RAGas中文评测数据集生成器',
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
使用示例:
  # 基本使用（支持txt和pdf文件）
  python generate_chinese_rag_dataset.py --docs_dir ./chinese_books --output ./rag_dataset.json

  # 使用单个PDF文件
  python generate_chinese_rag_dataset.py --docs_dir ./data/book.pdf --output ./rag_dataset.json

  # 指定测试集大小
  python generate_chinese_rag_dataset.py --docs_dir ./chinese_books --output ./rag_dataset.json --test_size 100

  # 使用DashScope（阿里云）
  python generate_chinese_rag_dataset.py --docs_dir ./chinese_books --output ./rag_dataset.json --llm_provider dashscope

  # 使用SiliconFlow（GLM-4.1V-9B-Thinking）
  python generate_chinese_rag_dataset.py --docs_dir ./chinese_books --output ./rag_dataset.json --llm_provider siliconflow

  # 调整分块大小
  python generate_chinese_rag_dataset.py --docs_dir ./chinese_books --output ./rag_dataset.json --chunk_size 1000

支持的文件格式:
  - txt: 纯文本文件（默认支持）
  - pdf: PDF文档（需先运行: pip install pypdf）

注意:
  --docs_dir 可以是目录路径或单个文件路径
        """
    )

    parser.add_argument('--docs_dir', type=str, default='./chinese_books',
                       help='中文文档目录路径或单个文件路径 (默认: ./chinese_books)')
    parser.add_argument('--output', type=str, default='./chinese_rag_dataset.json',
                       help='输出文件路径 (默认: ./chinese_rag_dataset.json)')
    parser.add_argument('--test_size', type=int, default=50,
                       help='测试集大小 (默认: 50)')
    parser.add_argument('--chunk_size', type=int, default=800,
                       help='分块大小，中文字符数 (默认: 800)')
    parser.add_argument('--llm_provider', type=str, default='siliconflow',
                       choices=['openai', 'dashscope', 'siliconflow'],
                       help='LLM提供商: openai, dashscope 或 siliconflow (默认: siliconflow)')

    args = parser.parse_args()

    # 检查环境变量
    if args.llm_provider == "openai":
        if not os.environ.get("OPENAI_API_KEY"):
            print("❌ 错误: 请设置环境变量 OPENAI_API_KEY")
            print("   方法1: export OPENAI_API_KEY='your-api-key'")
            print("   方法2: 在脚本中设置 os.environ['OPENAI_API_KEY'] = 'your-api-key'")
            sys.exit(1)

    elif args.llm_provider == "dashscope":
        if not os.environ.get("DASHSCOPE_API_KEY"):
            print("❌ 错误: 请设置环境变量 DASHSCOPE_API_KEY")
            print("   方法1: export DASHSCOPE_API_KEY='your-api-key'")
            print("   方法2: 在脚本中设置 os.environ['DASHSCOPE_API_KEY'] = 'your-api-key'")
            sys.exit(1)

    elif args.llm_provider == "siliconflow":
        # API Key 已在代码中硬编码，无需检查环境变量
        pass

    # 检查文档目录
    if not os.path.exists(args.docs_dir):
        print(f"❌ 错误: 文档路径不存在: {args.docs_dir}")
        print(f"   请创建目录并放置中文txt/pdf文件:")
        print(f"   mkdir -p {args.docs_dir}")
        print(f"   # 然后将中文文件放入该目录")
        sys.exit(1)

    # 执行构建
    try:
        dataset = build_complete_chinese_rag_dataset(
            docs_directory=args.docs_dir,
            output_path=args.output,
            test_size=args.test_size,
            chunk_size=args.chunk_size,
            llm_provider=args.llm_provider
        )

        if dataset:
            print("✅ 数据集构建成功!")
            print("\n💡 使用建议:")
            print("   1. 在浏览器中打开HTML报告查看详细信息")
            print("   2. 检查生成的问答对质量")
            print("   3. 根据需要调整参数重新生成")
        else:
            print("❌ 数据集构建失败")
            sys.exit(1)

    except KeyboardInterrupt:
        print("\n\n⚠️  用户中断操作")
        sys.exit(0)
    except Exception as e:
        print(f"\n❌ 发生错误: {e}")
        import traceback
        traceback.print_exc()
        sys.exit(1)


if __name__ == "__main__":
    main()
