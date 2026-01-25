import time
from typing import List, Optional, Dict, Tuple


class EmbeddingCache:
    """Simple TTL-based in-memory cache for embeddings.

    Keeps a mapping of text_hash -> (expiry_timestamp, embedding_vector).
    """

    def __init__(self, ttl_seconds: int = 600, max_size: int = 10000):
        self.ttl_seconds = ttl_seconds
        self.max_size = max_size
        self._store: Dict[str, Tuple[float, List[float]]] = {}
        self._hits = 0
        self._misses = 0

    def _cleanup(self) -> None:
        now = time.time()
        expired = [k for k, (exp, _) in self._store.items() if exp <= now]
        for k in expired:
            self._store.pop(k, None)

    def get(self, key: str) -> Optional[List[float]]:
        self._cleanup()
        if key in self._store:
            exp, vec = self._store[key]
            if exp > time.time():
                self._hits += 1
                return vec
            else:
                self._store.pop(key, None)
        self._misses += 1
        return None

    def set(self, key: str, embedding: List[float], ttl_seconds: Optional[int] = None) -> None:
        self._cleanup()
        if len(self._store) >= self.max_size:
            # Remove the oldest item (simple strategy)
            oldest_key = min(self._store.items(), key=lambda kv: kv[1][0])[0]
            self._store.pop(oldest_key, None)
        ttl = ttl_seconds if ttl_seconds is not None else self.ttl_seconds
        self._store[key] = (time.time() + ttl, embedding)

    def stats(self) -> dict:
        return {"size": len(self._store), "hits": self._hits, "misses": self._misses}
