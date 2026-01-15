package com.abassistant.memory.store;

import com.abassistant.memory.model.EpisodicMemoryEntry;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FileEpisodicMemoryStore implements EpisodicMemoryStore {
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final Path baseDir;

  public FileEpisodicMemoryStore(String memoryDir) {
    Path root = Paths.get(memoryDir == null || memoryDir.trim().isEmpty() ? "data/memory" : memoryDir.trim());
    this.baseDir = root.resolve("episodic");
  }

  @Override
  public void append(EpisodicMemoryEntry entry) {
    if (entry == null) {
      return;
    }
    String sessionId = safe(entry.getSessionId());
    if (sessionId.isEmpty()) {
      return;
    }
    try {
      Files.createDirectories(baseDir);
      Path file = baseDir.resolve(sessionId + ".jsonl");
      String line = objectMapper.writeValueAsString(entry) + "\n";
      Files.write(
          file,
          line.getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE,
          StandardOpenOption.WRITE,
          StandardOpenOption.APPEND);
    } catch (Exception ignored) {
      // ignore
    }
  }

  @Override
  public List<EpisodicMemoryEntry> search(String sessionId, String query, int limit) {
    String sid = safe(sessionId);
    if (sid.isEmpty()) {
      return Collections.emptyList();
    }
    String q = query == null ? "" : query.trim().toLowerCase();
    if (limit <= 0) {
      limit = 8;
    }
    if (limit > 100) {
      limit = 100;
    }

    Path file = baseDir.resolve(sid + ".jsonl");
    if (!Files.exists(file)) {
      return Collections.emptyList();
    }

    List<EpisodicMemoryEntry> matched = new ArrayList<EpisodicMemoryEntry>();
    try {
      List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
      for (String line : lines) {
        if (line == null || line.trim().isEmpty()) {
          continue;
        }
        try {
          EpisodicMemoryEntry e = objectMapper.readValue(line, EpisodicMemoryEntry.class);
          if (e == null || e.getText() == null) {
            continue;
          }
          if (q.isEmpty() || e.getText().toLowerCase().contains(q)) {
            matched.add(e);
          }
        } catch (Exception ignored) {
          // skip
        }
      }
    } catch (Exception ignored) {
      return Collections.emptyList();
    }

    matched.sort(Comparator.comparingLong(EpisodicMemoryEntry::getCreatedAt).reversed());
    if (matched.size() <= limit) {
      return matched;
    }
    return new ArrayList<EpisodicMemoryEntry>(matched.subList(0, limit));
  }

  private static String safe(String value) {
    if (value == null) {
      return "";
    }
    String v = value.trim();
    if (v.isEmpty()) {
      return "";
    }
    return v.replaceAll("[^a-zA-Z0-9._-]", "_");
  }
}

