from typing import List
import requests

from embedding_provider import EmbeddingProvider, EmbeddingUnavailableError, EmbeddingQuotaExceededError


class VolcanoEngineProvider(EmbeddingProvider):
    """Volcano Engine 文本嵌入提供商的骨架实现"""

    def __init__(self, access_key: str, secret_key: str, endpoint: str = "https://open.volcengineapi.com/rest/2.0/nlp/v1/embedding", model: str = "text-embedding-3B", timeout: int = 5):
        self._ak = access_key
        self._sk = secret_key
        self._endpoint = endpoint
        self._model = model
        self._timeout = timeout

    @property
    def name(self) -> str:
        return "VolcanoEngine"

    def health(self) -> bool:
        try:
            resp = requests.get(self._endpoint, timeout=2)
            return resp.status_code == 200
        except Exception:
            return False

    def embed(self, text: str) -> List[float]:
        if not text:
            return []
        payload = {"text": text, "model": self._model}
        # This is a placeholder; replace with the actual Volcano Engine signature/auth scheme
        headers = {
            "Content-Type": "application/json",
            # The following is a placeholder for real signing/auth header
            "Authorization": f"Signature {self._ak}:{self._sk}"
        }
        try:
            resp = requests.post(self._endpoint, json=payload, headers=headers, timeout=self._timeout)
        except requests.RequestException as e:
            raise EmbeddingUnavailableError(str(e))

        if resp.status_code == 200:
            data = resp.json()
            vec = data.get("embedding") or data.get("data", {}).get("embedding") or []
            if isinstance(vec, list):
                return vec
            raise EmbeddingUnavailableError("Invalid embedding payload from VolcanoEngine")
        elif resp.status_code in (403, 429):
            raise EmbeddingQuotaExceededError(f"VolcanoEngine quota/forbidden: {resp.status_code} {resp.text}")
        else:
            raise EmbeddingUnavailableError(f"VolcanoEngine error: {resp.status_code} {resp.text}")
