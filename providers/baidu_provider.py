import time
import requests
from typing import List

from embedding_provider import EmbeddingProvider, EmbeddingUnavailableError, EmbeddingQuotaExceededError


class BaiduProvider(EmbeddingProvider):
    """百度文本嵌入提供商骨架实现"""

    def __init__(self, client_id: str, client_secret: str, token_endpoint: str = "https://aip.baidubce.com/oauth/2.0/token"):
        self._client_id = client_id
        self._client_secret = client_secret
        self._token_endpoint = token_endpoint
        self._token = None
        self._token_expiry = 0
        self._endpoint = "https://aip.baidubce.com/rest/2.0/nlp/v1/embedding"
        self._timeout = 5

    @property
    def name(self) -> str:
        return "Baidu"

    def _ensure_token(self):
        now = time.time()
        if self._token is None or now >= self._token_expiry:
            resp = requests.post(self._token_endpoint, data={
                "grant_type": "client_credentials",
                "client_id": self._client_id,
                "client_secret": self._client_secret
            }, timeout=self._timeout)
            if resp.status_code != 200:
                raise EmbeddingUnavailableError("Failed to obtain Baidu access token")
            j = resp.json()
            self._token = j.get("access_token")
            expires_in = int(j.get("expires_in", 3600))
            self._token_expiry = now + expires_in - 60

    def health(self) -> bool:
        try:
            self._ensure_token()
            return True
        except Exception:
            return False

    def embed(self, text: str) -> List[float]:
        if not text:
            return []
        self._ensure_token()
        headers = {
            "Content-Type": "application/json",
            "Authorization": f"Bearer {self._token}"
        }
        payload = {"text": text}
        try:
            resp = requests.post(self._endpoint, json=payload, headers=headers, timeout=self._timeout)
        except requests.RequestException as e:
            raise EmbeddingUnavailableError(str(e))

        if resp.status_code == 200:
            data = resp.json()
            vec = data.get("embedding") or data.get("data", {}).get("embedding") or []
            if isinstance(vec, list):
                return vec
            raise EmbeddingUnavailableError("Invalid embedding payload from Baidu")
        elif resp.status_code in (403, 429):
            raise EmbeddingQuotaExceededError(f"Baidu quota error: {resp.status_code} {resp.text}")
        else:
            raise EmbeddingUnavailableError(f"Baidu error: {resp.status_code} {resp.text}")
