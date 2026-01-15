package com.abassistant.memory.store;

import com.abassistant.memory.model.SessionMemory;

public interface SessionMemoryStore {
  SessionMemory get(String sessionId);

  void upsert(SessionMemory memory);
}

