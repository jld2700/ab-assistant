package com.abassistant.memory.store;

import com.abassistant.memory.model.MiddleSummary;
import com.abassistant.memory.model.SessionMemory;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ConcurrentHashMap;

public class FileSessionMemoryStore implements SessionMemoryStore {
  private final ObjectMapper objectMapper =
      new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
  private final Path baseDir;
  private final ConcurrentHashMap<String, SessionMemory> cache = new ConcurrentHashMap<String, SessionMemory>();

  public FileSessionMemoryStore(String memoryDir) {
    Path root = Paths.get(memoryDir == null || memoryDir.trim().isEmpty() ? "data/memory" : memoryDir.trim());
    this.baseDir = root.resolve("sessions");
  }

  @Override
  public SessionMemory get(String sessionId) {
    String key = safe(sessionId);
    if (key.isEmpty()) {
      return null;
    }
    SessionMemory cached = cache.get(key);
    if (cached != null) {
      return cached;
    }
    Path file = baseDir.resolve(key + ".json");
    if (!Files.exists(file)) {
      return null;
    }
    try {
      String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
      if (json == null || json.trim().isEmpty()) {
        return null;
      }
      SessionMemory loaded = objectMapper.readValue(json, SessionMemory.class);
      if (loaded.getMessages() == null) {
        loaded.setMessagesFull(null);
      }
      if (loaded.getInitialMessages() == null) {
        loaded.setInitialMessages(null);
      }
      if (loaded.getRecentMessages() == null) {
        loaded.setRecentMessages(null);
      }
      if (loaded.getMiddleSummary() == null) {
        loaded.setMiddleSummary(new MiddleSummary());
      }
      cache.put(key, loaded);
      return loaded;
    } catch (Exception ignored) {
      return null;
    }
  }

  @Override
  public void upsert(SessionMemory memory) {
    if (memory == null) {
      return;
    }
    String key = safe(memory.getSessionId());
    if (key.isEmpty()) {
      return;
    }
    try {
      Files.createDirectories(baseDir);
      Path file = baseDir.resolve(key + ".json");
      String json = objectMapper.writeValueAsString(memory);
      Files.write(
          file,
          json.getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE);
      cache.put(key, memory);
    } catch (Exception ignored) {
      // ignore
    }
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
