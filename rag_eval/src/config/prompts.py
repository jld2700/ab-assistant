"""Prompt templates for RAG generation."""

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
