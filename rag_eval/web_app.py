"""
RAG Evaluation System - Web UI

Streamlit-based web interface for visualizing evaluation results.
"""

import sys
from pathlib import Path
import json
import time

sys.path.insert(0, str(Path(__file__).parent / "src"))

import streamlit as st
import pandas as pd
import plotly.express as px
import plotly.graph_objects as go

from src.config.settings import settings
from src.dataset.rag_converter import CMRC2018ToRAGConverter, RagSample
from src.dataset.cmrc2018_loader import CMRC2018Loader
from src.vector_store import create_vector_store
from src.rag import DocumentRetriever, AnswerGenerator, RAGPipeline
from src.evaluation import (
    RetrievalMetricsCalculator,
    GenerationMetricsCalculator,
    PerformanceTracker,
    EvaluationRunner,
)

# Page configuration
st.set_page_config(
    page_title="RAG Evaluation System",
    page_icon="📊",
    layout="wide",
    initial_sidebar_state="expanded",
)

# Custom CSS
st.markdown("""
<style>
    .main-header {
        font-size: 2.5rem;
        font-weight: 700;
        color: #1f77b4;
        margin-bottom: 1rem;
    }
    .metric-card {
        background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
        padding: 1rem;
        border-radius: 0.5rem;
        color: white;
    }
    .stMetric {
        background-color: #f0f2f6;
        padding: 1rem;
        border-radius: 0.5rem;
    }
</style>
""", unsafe_allow_html=True)


def load_evaluation_report(report_path: str):
    """Load evaluation report from JSON file."""
    try:
        with open(report_path, "r") as f:
            return json.load(f)
    except:
        return None


def list_reports():
    """List all available evaluation reports."""
    reports_dir = Path("reports")
    if not reports_dir.exists():
        return []

    reports = []
    for file in reports_dir.glob("evaluation_report_*.json"):
        try:
            with open(file, "r") as f:
                data = json.load(f)
                reports.append({
                    "file": str(file),
                    "run_id": data.get("run_id", "unknown"),
                    "timestamp": data.get("timestamp", "unknown"),
                    "num_samples": data.get("num_samples", 0),
                })
        except:
            continue

    return sorted(reports, key=lambda x: x["timestamp"], reverse=True)


def render_metrics_dashboard(metrics: dict):
    """Render metrics dashboard with charts."""
    col1, col2, col3, col4 = st.columns(4)

    # Retrieval metrics
    with col1:
        st.metric("MRR", f"{metrics['retrieval']['mrr']:.3f}")
    with col2:
        st.metric("NDCG", f"{metrics['retrieval']['ndcg']:.3f}")
    with col3:
        st.metric("MAP", f"{metrics['retrieval']['map']:.3f}")
    with col4:
        st.metric("F1 Score", f"{metrics['generation']['f1']:.3f}")

    # Precision@K and Recall@K charts
    col1, col2 = st.columns(2)

    with col1:
        st.subheader("Precision@K")
        p_at_k = {
            "K": ["P@1", "P@3", "P@5"],
            "Score": [
                metrics["retrieval"]["precision_at_1"],
                metrics["retrieval"]["precision_at_3"],
                metrics["retrieval"]["precision_at_5"],
            ]
        }
        fig_p = px.bar(p_at_k, x="K", y="Score", title="Precision@K", color="Score",
                       color_continuous_scale="Blues")
        fig_p.update_layout(yaxis_range=[0, 1])
        st.plotly_chart(fig_p, use_container_width=True)

    with col2:
        st.subheader("Recall@K")
        r_at_k = {
            "K": ["R@3", "R@5"],
            "Score": [
                metrics["retrieval"]["recall_at_3"],
                metrics["retrieval"]["recall_at_5"],
            ]
        }
        fig_r = px.bar(r_at_k, x="K", y="Score", title="Recall@K", color="Score",
                      color_continuous_scale="Greens")
        fig_r.update_layout(yaxis_range=[0, 1])
        st.plotly_chart(fig_r, use_container_width=True)

    # Generation metrics
    st.subheader("Generation Quality Metrics")
    gen_metrics = {
        "Metric": ["Exact Match", "F1", "BLEU", "ROUGE-1", "ROUGE-2", "ROUGE-L"],
        "Score": [
            metrics["generation"]["exact_match"],
            metrics["generation"]["f1"],
            metrics["generation"]["bleu"],
            metrics["generation"]["rouge1"],
            metrics["generation"]["rouge2"],
            metrics["generation"]["rougeL"],
        ]
    }
    fig_gen = px.bar(gen_metrics, x="Metric", y="Score", title="Generation Metrics",
                      color="Score", color_continuous_scale="Viridis")
    fig_gen.update_layout(yaxis_range=[0, 1])
    st.plotly_chart(fig_gen, use_container_width=True)

    # RAGAS metrics (if available)
    if "ragas" in metrics and metrics["ragas"]:
        st.subheader("🎯 RAGAS Metrics")
        ragas = metrics["ragas"]

        # Display RAGAS metrics
        ragas_metric_names = {
            "faithfulness": "忠信度 (Faithfulness)",
            "answer_relevancy": "答案相关度 (Answer Relevancy)",
            "context_precision": "上下文精确度 (Context Precision)",
            "context_recall": "上下文召回度 (Context Recall)",
        }

        # Create columns for RAGAS metrics
        cols = st.columns(len(ragas))
        for i, (key, col) in enumerate(zip(ragas.keys(), cols)):
            metric_data = ragas[key]
            if isinstance(metric_data, dict) and "mean" in metric_data:
                mean_val = metric_data["mean"]
                name = ragas_metric_names.get(key, key)
                col.metric(name, f"{mean_val:.3f}")
            else:
                name = ragas_metric_names.get(key, key)
                col.metric(name, f"{float(metric_data):.3f}" if isinstance(metric_data, (int, float)) else "N/A")

        # RAGAS bar chart
        ragas_chart_data = {
            "Metric": [],
            "Score": [],
        }
        for key, value in ragas.items():
            name = ragas_metric_names.get(key, key)
            if isinstance(value, dict) and "mean" in value:
                ragas_chart_data["Metric"].append(name)
                ragas_chart_data["Score"].append(value["mean"])
            elif isinstance(value, (int, float)):
                ragas_chart_data["Metric"].append(name)
                ragas_chart_data["Score"].append(float(value))

        if ragas_chart_data["Metric"]:
            fig_ragas = px.bar(
                ragas_chart_data, x="Metric", y="Score",
                title="RAGAS 评估指标",
                color="Score", color_continuous_scale="RdYlGn"
            )
            fig_ragas.update_layout(yaxis_range=[0, 1])
            st.plotly_chart(fig_ragas, use_container_width=True)
        else:
            # RAGAS not available or failed - show message
            st.info("💡 **RAGAS 指标未启用**")
            st.caption("RAGAS 指标（信任度、答案相关度等）需要安装 ragas 库才能使用。请运行以下命令安装：")
            st.code("pip install ragas", language="bash")
            st.caption("安装后刷新页面即可查看 RAGAS 指标。")

    # Performance metrics
    if "performance" in metrics and "total" in metrics["performance"]:
        st.subheader("Performance Metrics")
        perf = metrics["performance"]["total"]
        col1, col2, col3, col4 = st.columns(4)
        col1.metric("Avg Time", f"{perf['avg_ms']:.1f}ms")
        col2.metric("Min Time", f"{perf['min_ms']:.1f}ms")
        col3.metric("Max Time", f"{perf['max_ms']:.1f}ms")
        col4.metric("P95 Time", f"{perf['p95_ms']:.1f}ms")


def render_run_evaluation():
    """Render the run evaluation page."""
    st.header("🚀 Run New Evaluation")

    col1, col2 = st.columns([2, 1])

    with col1:
        st.subheader("Dataset Configuration")
        dataset_source = st.radio(
            "Dataset Source",
            ["Load from CMRC2018 (HuggingFace)", "Load from processed file"],
            label_visibility="collapsed"
        )

        if dataset_source == "Load from CMRC2018 (HuggingFace)":
            st.info("Will download/load CMRC2018 dataset from HuggingFace")
            use_hf = True
        else:
            dataset_path = st.text_input("Dataset Path", "data/processed/rag_dataset.json")
            use_hf = False

        num_samples = st.slider("Number of samples to evaluate", 1, 100, 10)

    with col2:
        st.subheader("RAG Configuration")
        top_k = st.slider("Top-K (documents to retrieve)", 1, 10, 5)
        vector_store = st.selectbox("Vector Store", ["chroma", "faiss"])

        # Embedding model selection (SiliconFlow cloud only)
        st.subheader("🔤 Embedding Configuration")
        embedding_model = st.text_input(
            "SiliconFlow Model",
            value="BAAI/bge-m3",
            help="SiliconFlow embedding model name"
        )
        siliconflow_api_key = st.text_input("SiliconFlow API Key", "sk-oyqqffxtmqmqneunhverxnsrcxafhdhmzwlaiqjhbgpabvtt", type="password", help="Your SiliconFlow API key")
        if not siliconflow_api_key:
            st.warning("⚠️ Please provide SiliconFlow API key")

        st.caption(f"📦 Current: {embedding_model}")

    st.subheader("LLM Configuration")
    col1, col2 = st.columns(2)
    with col1:
        api_key = st.text_input("OpenAI API Key", "sk-6be9a80f37ef49b19585ba0346115e01", type="password")
    with col2:
        model = st.text_input("Model", "deepseek-chat")

    if st.button("▶️ Start Evaluation", type="primary", use_container_width=True):
        if not api_key:
            st.error("Please provide an OpenAI API Key")
            return
        if not siliconflow_api_key:
            st.error("Please provide SiliconFlow API Key")
            return

        # Progress bar
        progress_bar = st.progress(0)
        status_text = st.empty()

        try:
            # Update settings
            import os
            os.environ["OPENAI_API_KEY"] = api_key
            os.environ["SILICONFLOW_API_KEY"] = siliconflow_api_key

            status_text.text(f"Using cloud embedding: {embedding_model}...")
            progress_bar.progress(5)

            status_text.text("Loading dataset...")
            progress_bar.progress(10)

            if use_hf:
                loader = CMRC2018Loader()
                data = loader.load()
                st.info(f"Loaded dataset with splits: {list(data.keys())}")

                # Check validation split
                if "validation" not in data:
                    st.error(f"❌ 'validation' split not found. Available splits: {list(data.keys())}")
                    progress_bar.empty()
                    return

                st.info(f"Validation split has {len(data['validation'])} samples")

                converter = CMRC2018ToRAGConverter()
                # Use select() to get a list of row dictionaries, not a dict of columns
                val_data = list(data["validation"].select(range(min(num_samples, len(data["validation"])))))
                st.info(f"Converting {len(val_data)} samples...")

                samples = converter.convert_dataset(val_data)
                st.info(f"Converted {len(samples)} samples successfully")
            else:
                converter = CMRC2018ToRAGConverter()
                samples = converter.load_rag_dataset(dataset_path)
                samples = samples[:num_samples]

            # Validate samples
            if not samples:
                st.error("❌ No valid samples found. Please check your dataset.")
                progress_bar.empty()
                return

            # Check if samples have contexts
            samples_with_contexts = [s for s in samples if s.contexts]
            if not samples_with_contexts:
                st.warning("⚠️ Warning: All samples have empty contexts. Evaluation may not work properly.")
            elif len(samples_with_contexts) < len(samples):
                st.warning(f"⚠️ Warning: {len(samples) - len(samples_with_contexts)} samples have no contexts.")

            progress_bar.progress(30)
            status_text.text(f"Loaded {len(samples)} samples. Initializing components...")

            vector_store_inst = create_vector_store(
                collection_name="web_eval",
                store_type=vector_store,
                embedding_model=embedding_model,
            )
            retriever = DocumentRetriever(vector_store=vector_store_inst, top_k=top_k)
            generator = AnswerGenerator(model=model, api_key=api_key)
            pipeline = RAGPipeline(retriever=retriever, generator=generator)

            progress_bar.progress(50)
            status_text.text("Running evaluation...")

            runner = EvaluationRunner(
                pipeline=pipeline,
                vector_store=vector_store_inst,
                output_dir="reports",
                embedding_model=embedding_model,
                use_ragas=True,  # Explicitly enable RAGAS
                ragas_llm_model=model,  # Use same LLM for RAGAS evaluation
                ragas_llm_api_key=api_key,  # Use same API key for RAGAS evaluation
            )
            report = runner.run(samples, top_k=top_k)

            progress_bar.progress(100)
            status_text.text("Evaluation complete!")

            st.success("✅ Evaluation completed successfully!")

            st.json(report)

        except Exception as e:
            import traceback
            st.error(f"❌ Evaluation failed: {str(e)}")
            st.error(f"**Error Type:** {type(e).__name__}")

            # Show full traceback in an expander
            with st.expander("📋 Full Error Traceback"):
                st.code(traceback.format_exc())

            progress_bar.empty()


def render_view_reports():
    """Render the view reports page."""
    st.header("📊 Evaluation Reports")

    reports = list_reports()

    if not reports:
        st.info("No evaluation reports found. Run an evaluation first.")
        return

    # Report selector
    report_options = [f"{r['timestamp']} - {r['run_id']} ({r['num_samples']} samples)" for r in reports]
    selected_idx = st.selectbox("Select Report", range(len(reports)), format_func=lambda i: report_options[i])

    if selected_idx is not None:
        report = load_evaluation_report(reports[selected_idx]["file"])

        if report:
            # Report info
            col1, col2, col3, col4 = st.columns(4)
            col1.metric("Run ID", report["run_id"])
            col2.metric("Timestamp", report["timestamp"])
            col3.metric("Samples", report["num_samples"])

            # Show embedding model from config
            config = report.get("config", {})
            embedding_model = config.get("embedding_model", settings.embedding_model)
            col4.metric("🔤 Embedding", embedding_model[:20] + "..." if len(embedding_model) > 20 else embedding_model)

            # Config
            with st.expander("⚙️ Configuration"):
                st.json(config)

            # Metrics dashboard
            render_metrics_dashboard(report.get("metrics", {}))

            # Raw data
            with st.expander("📄 Raw Report Data"):
                st.json(report)


def render_qa_demo():
    """Render the Q&A demo page."""
    st.header("💬 RAG Q&A Demo")

    col1, col2 = st.columns([3, 1])

    with col2:
        st.subheader("Settings")
        top_k = st.slider("Top-K", 1, 10, 3)
        temperature = st.slider("Temperature", 0.0, 1.0, 0.7, 0.1)
        api_key = st.text_input("API Key", type="password")

        # Embedding model info
        st.markdown("---")
        st.markdown("**Embedding Model**")
        st.caption(settings.embedding_model)
        st.caption(f"Device: {settings.embedding_device}")

    with col1:
        st.subheader("Ask a Question")
        question = st.text_area("Question", "Python是什么？", height=100)

        if st.button("🔍 Get Answer", type="primary"):
            if not api_key:
                st.error("Please provide an OpenAI API Key")
                return

            with st.spinner("Retrieving and generating..."):
                try:
                    # Setup
                    import os
                    os.environ["OPENAI_API_KEY"] = api_key

                    vector_store = create_vector_store(collection_name="demo")
                    retriever = DocumentRetriever(vector_store=vector_store, top_k=top_k)
                    generator = AnswerGenerator(temperature=temperature, api_key=api_key)
                    pipeline = RAGPipeline(retriever=retriever, generator=generator)

                    # Add some demo documents
                    vector_store.clear()
                    demo_docs = [
                        {"id": "doc1", "text": "Python是一种广泛使用的高级编程语言，由Guido van Rossum于1991年创建。"},
                        {"id": "doc2", "text": "Python支持多种编程范式，包括面向对象、命令式、函数式和过程式编程。"},
                        {"id": "doc3", "text": "Python的设计哲学强调代码的可读性和简洁的语法。"},
                        {"id": "doc4", "text": "Python被广泛用于Web开发、数据分析、人工智能、科学计算等领域。"},
                        {"id": "doc5", "text": "Python拥有丰富的标准库和第三方包生态系统，如NumPy、Pandas、Django等。"},
                    ]
                    vector_store.add_documents(demo_docs)

                    # Run pipeline
                    result = pipeline.run(question)

                    # Display results
                    st.subheader("Generated Answer")
                    st.success(result.answer)

                    with st.expander("📚 Retrieved Contexts"):
                        for doc in result.retrieved_docs:
                            st.write(f"**Rank {doc.rank}** (Score: {doc.score:.3f})")
                            st.info(doc.content)

                    col1, col2 = st.columns(2)
                    col1.metric("Retrieval Time", f"{result.retrieval_time_ms:.1f}ms")
                    col2.metric("Generation Time", f"{result.generation_time_ms:.1f}ms")

                except Exception as e:
                    st.error(f"Error: {str(e)}")


def main():
    """Main application."""

    # Sidebar
    with st.sidebar:
        st.title("🤖 RAG Eval")
        st.markdown("---")

        page = st.radio(
            "Navigation",
            ["📊 View Reports", "🚀 Run Evaluation", "💬 Q&A Demo"],
            label_visibility="collapsed"
        )

        st.markdown("---")
        st.markdown("### About")
        st.markdown("""
        **RAG Evaluation System**

        Evaluate your RAG systems with:
        - CMRC2018 dataset
        - Multiple metrics (MRR, NDCG, F1, BLEU, etc.)
        - Interactive visualizations
        """)

    # Main content
    if page == "📊 View Reports":
        render_view_reports()
    elif page == "🚀 Run Evaluation":
        render_run_evaluation()
    elif page == "💬 Q&A Demo":
        render_qa_demo()


if __name__ == "__main__":
    main()
