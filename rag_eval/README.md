# RAG Evaluation System

A Python-based evaluation system for Retrieval-Augmented Generation (RAG) systems using CMRC2018 dataset and RAGAS framework.

## Features

- **Dataset Support**: CMRC2018 Chinese reading comprehension dataset with RAG format conversion
- **Vector Stores**: ChromaDB and FAISS support
- **Comprehensive Metrics**:
  - Retrieval metrics (P@K, R@K, MRR, NDCG, MAP)
  - Generation metrics (EM, F1, BLEU, ROUGE)
  - Performance metrics (latency, throughput, percentiles)
  - RAGAS metrics (faithfulness, answer relevancy, context precision/recall) - optional
- **Flexible Pipeline**: Configurable retriever and generator components
- **Web UI**: Interactive Streamlit-based dashboard for visualization

## Installation

```bash
cd rag_eval

# Create virtual environment
python -m venv .venv
source .venv/bin/activate  # On Windows: .venv\Scripts\activate

# Install dependencies
pip install -r requirements.txt
```

## Configuration

Create a `.env` file:

```bash
cp .env.example .env
```

The system is pre-configured for **DeepSeek** (recommended for cost efficiency):

```env
# LLM Configuration (DeepSeek - Default)
DEEPSEEK_API_KEY=your_deepseek_api_key_here
DEEPSEEK_BASE_URL=https://api.deepseek.com/v1
DEEPSEEK_MODEL=deepseek-chat
```

Or use OpenAI:

```env
# LLM Configuration (OpenAI)
DEEPSEEK_API_KEY=your_openai_api_key
DEEPSEEK_BASE_URL=https://api.openai.com/v1
DEEPSEEK_MODEL=gpt-3.5-turbo
```

## Quick Start

### Web UI (Recommended)

```bash
# Start the web interface
streamlit run web_app.py
```

The web UI provides:
- **📊 View Reports**: Browse and visualize evaluation results
- **🚀 Run Evaluation**: Configure and run new evaluations
- **💬 Q&A Demo**: Interactive RAG Q&A demo

### Command Line

```bash
# Run evaluation with sample data
python run_evaluation.py --quick-test

# Run full evaluation
python run_evaluation.py --dataset-path data/processed/rag_dataset.json --top-k 5

# Verbose mode
python run_evaluation.py --verbose
```

## Project Structure

```
rag_eval/
├── data/               # Data directory
│   ├── raw/           # Raw CMRC2018 data
│   ├── processed/     # Converted RAG format
│   └── vectors/       # Vector indices
├── src/
│   ├── dataset/       # Dataset loading and conversion
│   │   ├── cmrc2018_loader.py
│   │   └── rag_converter.py
│   ├── rag/           # RAG pipeline components
│   │   ├── retriever.py
│   │   ├── generator.py
│   │   └── pipeline.py
│   ├── evaluation/    # Evaluation metrics and runners
│   │   ├── retrieval_metrics.py
│   │   ├── generation_metrics.py
│   │   ├── performance_tracker.py
│   │   ├── ragas_evaluator.py
│   │   └── runner.py
│   ├── vector_store/  # Vector store implementations
│   │   ├── base.py
│   │   ├── chroma_store.py
│   │   └── faiss_store.py
│   └── config/        # Configuration
│       ├── settings.py
│       └── prompts.py
├── reports/           # Evaluation reports
├── tests/             # Test files
└── run_evaluation.py  # Main entry point
```

## Usage Examples

### Python API

```python
from src.dataset.cmrc2018_loader import CMRC2018Loader
from src.dataset.rag_converter import CMRC2018ToRAGConverter
from src.vector_store import create_vector_store
from src.rag import DocumentRetriever, AnswerGenerator, RAGPipeline
from src.evaluation import EvaluationRunner

# Load and convert dataset
loader = CMRC2018Loader()
data = loader.load()
converter = CMRC2018ToRAGConverter()
samples = converter.convert_dataset(data['validation'])

# Setup RAG pipeline
vector_store = create_vector_store()
retriever = DocumentRetriever(vector_store=vector_store, top_k=5)
generator = AnswerGenerator()
pipeline = RAGPipeline(retriever=retriever, generator=generator)

# Run evaluation
runner = EvaluationRunner(pipeline, vector_store)
report = runner.run(samples, top_k=5)

print(report)
```

### Understanding Metrics

#### Retrieval Metrics
- **Precision@K**: Fraction of retrieved docs that are relevant
- **Recall@K**: Fraction of relevant docs that are retrieved
- **MRR**: Mean Reciprocal Rank (1/rank of first relevant)
- **NDCG**: Normalized Discounted Cumulative Gain
- **MAP**: Mean Average Precision

#### Generation Metrics
- **Exact Match**: Binary exact match score
- **F1**: Token-level F1 score
- **BLEU**: N-gram overlap score
- **ROUGE**: Recall-oriented overlap score

## Testing

```bash
# Run all tests
pytest tests/ -v

# Run specific test file
pytest tests/test_dataset.py -v

# Run with coverage
pytest tests/ --cov=src --cov-report=html
```

## Optional: RAGAS Integration

To enable RAGAS metrics (faithfulness, answer relevancy, context precision/recall):

```bash
pip install ragas
```

The evaluation system will automatically detect RAGAS and include the metrics.
