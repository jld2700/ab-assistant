"""Configuration settings for RAG evaluation system."""

from pydantic_settings import BaseSettings
from pydantic import Field
from typing import Literal, Optional


class Settings(BaseSettings):
    """Application settings."""

    # LLM Configuration - DeepSeek
    deepseek_api_key: str = Field(default="", description="DeepSeek API key")
    deepseek_base_url: str = Field(default="https://api.deepseek.com/v1", description="DeepSeek base URL")
    deepseek_model: str = Field(default="deepseek-chat", description="DeepSeek model name")
    llm_temperature: float = Field(default=0.7, description="LLM temperature")

    # 火山引擎 Embedding Configuration
    volcengine_api_key: str = Field(default="", description="火山引擎 API key")
    volcengine_embedding_model: str = Field(
        default="Doubao-pro-embedding-0001",
        description="火山引擎 embedding model name"
    )
    volcengine_base_url: str = Field(
        default="https://ark.cn-beijing.volces.com/api/v3/embeddings",
        description="火山引擎 API base URL"
    )

    # SiliconFlow Embedding Configuration
    siliconflow_api_key: str = Field(default="sk-oyqqffxtmqmqneunhverxnsrcxafhdhmzwlaiqjhbgpabvtt", description="SiliconFlow API key")
    siliconflow_embedding_model: str = Field(
        default="BAAI/bge-m3",
        description="SiliconFlow embedding model name"
    )
    siliconflow_base_url: str = Field(
        default="https://api.siliconflow.cn/v1",
        description="SiliconFlow API base URL"
    )

    # New Embedding Configuration
    embedding_provider: Literal["local", "siliconflow", "volcengine"] = Field(
        default="siliconflow", description="Embedding service provider"
    )
    embedding_model: str = Field(
        default="BAAI/bge-m3",
        description="Embedding model name (provider-specific)"
    )
    embedding_dimension: Optional[int] = Field(default=None, description="Embedding dimension (auto-detected if None)")
    embedding_device: str = Field(default="cpu", description="Embedding computation device (local provider only)")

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
