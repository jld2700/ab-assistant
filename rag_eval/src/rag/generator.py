"""Answer generation for RAG pipeline."""

from typing import List
from openai import OpenAI
from loguru import logger

from src.config.settings import settings
from src.config.prompts import RAG_GENERATION_PROMPT
from src.rag.retriever import RetrievalResult


class AnswerGenerator:
    """Generates answers using LLM with retrieved context."""

    def __init__(
        self,
        model: str | None = None,
        api_key: str | None = None,
        base_url: str | None = None,
        temperature: float = 0.7,
        prompt_template: str | None = None,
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
        self.model = model or settings.deepseek_model
        self.api_key = api_key or settings.deepseek_api_key
        self.base_url = base_url or settings.deepseek_base_url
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
