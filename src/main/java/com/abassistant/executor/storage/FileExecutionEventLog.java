package com.abassistant.executor.storage;

import com.abassistant.executor.event.ExecutionEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FileExecutionEventLog implements ExecutionEventLog {
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final Path baseDir;

  public FileExecutionEventLog(@Value("${executor.eventLogDir:data/executions}") String dir) {
    this.baseDir = Paths.get(dir);
  }

  @Override
  public void append(ExecutionEvent event) {
    if (event == null || event.getWorkflowId() == null) {
      return;
    }
    try {
      Files.createDirectories(baseDir);
      String safeWorkflowId = safeFileName(event.getWorkflowId());
      Path file = baseDir.resolve(safeWorkflowId + ".jsonl");
      String line = objectMapper.writeValueAsString(event) + "\n";
      Files.write(
          file,
          line.getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE,
          StandardOpenOption.WRITE,
          StandardOpenOption.APPEND);
    } catch (Exception ignored) {
      // Intentionally ignore logging failures to avoid breaking execution.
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
