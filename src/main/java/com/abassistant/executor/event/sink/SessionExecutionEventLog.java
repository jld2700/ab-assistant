package com.abassistant.executor.event.sink;

import com.abassistant.executor.event.ExecutionEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Append-only session-level execution log: {@code data/sessions/{sessionId}.jsonl}. */
@Component
public class SessionExecutionEventLog {
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final Path baseDir;

  public SessionExecutionEventLog(@Value("${executor.sessionLogDir:data/sessions}") String dir) {
    this.baseDir = Paths.get(dir);
  }

  public void append(String sessionId, ExecutionEvent event) {
    if (sessionId == null || sessionId.trim().isEmpty() || event == null) {
      return;
    }
    try {
      Files.createDirectories(baseDir);
      String safeSessionId = safeFileName(sessionId);
      Path file = baseDir.resolve(safeSessionId + ".jsonl");
      String line = objectMapper.writeValueAsString(event) + "\n";
      Files.write(
          file,
          line.getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE,
          StandardOpenOption.WRITE,
          StandardOpenOption.APPEND);
    } catch (Exception ignored) {
      // best-effort
    }
  }

  private static String safeFileName(String value) {
    if (value == null) {
      return "unknown";
    }
    String v = value.trim();
    if (v.isEmpty()) {
      return "unknown";
    }
    return v.replaceAll("[^a-zA-Z0-9._-]", "_");
  }
}

