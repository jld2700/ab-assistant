package com.abassistant.memory;

import com.abassistant.config.MemoryProperties;
import com.abassistant.memory.model.MemoryContext;
import com.abassistant.memory.model.MiddleSummary;
import com.abassistant.memory.model.RecentItem;
import com.abassistant.memory.model.SemanticBullet;
import com.abassistant.memory.model.SessionMemory;
import com.abassistant.memory.model.SessionMemory.SessionMessage;
import com.abassistant.memory.store.EpisodicMemoryStore;
import com.abassistant.memory.store.SessionMemoryStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MemoryService {
  private final MemoryProperties properties;
  private final SessionMemoryStore sessionStore;
  private final EpisodicMemoryStore episodicStore;

  public MemoryService(MemoryProperties properties, SessionMemoryStore sessionStore, EpisodicMemoryStore episodicStore) {
    this.properties = properties;
    this.sessionStore = sessionStore;
    this.episodicStore = episodicStore;
  }

  public Map<String, Object> enrichContext(String sessionId, String query, Map<String, Object> baseContext) {
    Map<String, Object> merged =
        baseContext == null ? new HashMap<String, Object>() : new HashMap<String, Object>(baseContext);
    if (!properties.isEnabled()) {
      return merged;
    }
    String sid = safe(sessionId);
    if (sid.isEmpty()) {
      return merged;
    }
    MemoryContext ctx = buildMemoryContext(sid, query);
    merged.put("memory", ctx);
    return merged;
  }

  public MemoryContext buildMemoryContext(String sessionId, String query) {
    MemoryContext ctx = new MemoryContext();
    if (!properties.isEnabled()) {
      return ctx;
    }
    SessionMemory sessionMemory = sessionStore.get(sessionId);
    if (sessionMemory == null) {
      return ctx;
    }

    MiddleSummary ms = sessionMemory.getMiddleSummary();
    ctx.setMiddleSummary(ms);
    if (ms != null && ms.getConstraints() != null) {
      ctx.setConstraints(new ArrayList<String>(ms.getConstraints()));
    }

    ctx.setRecent(buildRecent(sessionMemory));

    List<SemanticBullet> semantic = new ArrayList<SemanticBullet>();
    List<com.abassistant.memory.model.EpisodicMemoryEntry> hits =
        episodicStore.search(sessionId, safe(query), properties.getSemanticMax());
    for (com.abassistant.memory.model.EpisodicMemoryEntry hit : hits) {
      if (hit == null || hit.getText() == null || hit.getText().trim().isEmpty()) {
        continue;
      }
      SemanticBullet b = new SemanticBullet();
      b.setText(hit.getText());
      b.setScore(0.5);
      b.setEvidenceRef(hit.getEvidenceRef());
      semantic.add(b);
    }
    ctx.setSemantic(semantic);
    return ctx;
  }

  private List<RecentItem> buildRecent(SessionMemory sessionMemory) {
    List<RecentItem> out = new ArrayList<RecentItem>();
    List<SessionMessage> messages = sessionMemory.getMessages();
    if (messages == null || messages.isEmpty()) {
      return out;
    }
    int max = properties.getRecentMax();
    if (max <= 0) {
      max = 12;
    }
    int start = Math.max(0, messages.size() - max);
    for (int i = start; i < messages.size(); i++) {
      SessionMessage m = messages.get(i);
      if (m == null) {
        continue;
      }
      RecentItem item = new RecentItem();
      item.setRole(m.getRole());
      item.setText(m.getText());
      item.setTs(m.getTs());
      out.add(item);
    }
    return out;
  }

  private static String safe(String value) {
    return value == null ? "" : value.trim();
  }
}

