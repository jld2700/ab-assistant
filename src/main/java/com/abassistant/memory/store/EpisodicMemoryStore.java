package com.abassistant.memory.store;

import com.abassistant.memory.model.EpisodicMemoryEntry;
import java.util.List;

public interface EpisodicMemoryStore {
  void append(EpisodicMemoryEntry entry);

  List<EpisodicMemoryEntry> search(String sessionId, String query, int limit);
}

