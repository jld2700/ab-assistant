from typing import List
import requests

from embedding_provider import EmbeddingProvider, EmbeddingUnavailableError, EmbeddingQuotaExceededError


class SiliconFlowProvider(EmbeddingProvider):
    """SiliconFlow Embedding 提供商的骨架实现。"""

    def __init__(self, api_key: str = "", endpoint: str = "https://api.siliconflow.cn/v1/embeddings", health_endpoint: str = None, timeout: int = 5):
        self._api_key = api_key
        self._endpoint = endpoint
        self._health_endpoint = health_endpoint or (self._endpoint + "/health" if self._endpoint else "")
        self._timeout = timeout

    @property
    def name(self) -> str:
        return "SiliconFlow"

    def health(self) -> bool:
        if not self._health_endpoint:
            return True
        try:
            resp = requests.get(self._health_endpoint, timeout=2)
            return resp.status_code == 200
        except Exception:
            return False

    def embed(self, text: str) -> List[float]:
        if not text:
            return []
        payload = {"text": text}
        headers = {"Authorization": f"Bearer {self._api_key}"} if self._api_key else {}
        try:
            resp = requests.post(self._endpoint, json=payload, headers=headers, timeout=self._timeout)
        except requests.RequestException as e:
            raise EmbeddingUnavailableError(str(e))

        if resp.status_code == 200:
            data = resp.json()
            vec = data.get("embedding") or data.get("embedding_vector") or data.get("vector") or []
            if isinstance(vec, list):
                return vec
            raise EmbeddingUnavailableError("Invalid embedding payload from SiliconFlow")
        elif resp.status_code in (403, 429):
            raise EmbeddingQuotaExceededError(f"SiliconFlow quota/forbidden: {resp.status_code} {resp.text}")
        else:
            raise EmbeddingUnavailableError(f"SiliconFlow error: {resp.status_code} {resp.text}")
