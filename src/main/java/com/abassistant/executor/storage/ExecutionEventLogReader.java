package com.abassistant.executor.storage;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ExecutionEventLogReader {
  private final ObjectMapper objectMapper =
      new ObjectMapper()
          .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
          // Keep this permissive: log reading should be resilient to schema drift.
          .configure(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true);
  private final Path baseDir;
  private final Path sessionBaseDir;

  public ExecutionEventLogReader(
      @Value("${executor.eventLogDir:data/executions}") String dir,
      @Value("${executor.sessionLogDir:data/sessions}") String sessionDir) {
    this.baseDir = Paths.get(dir);
    this.sessionBaseDir = Paths.get(sessionDir);
  }

  public List<String> listWorkflows() {
    if (!Files.exists(baseDir)) {
      return Collections.emptyList();
    }
    List<String> ids = new ArrayList<String>();
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(baseDir, "*.jsonl")) {
      for (Path path : stream) {
        String name = path.getFileName().toString();
        if (name.endsWith(".jsonl")) {
          ids.add(name.substring(0, name.length() - ".jsonl".length()));
        }
      }
    } catch (Exception ignored) {
      return Collections.emptyList();
    }
    Collections.sort(ids);
    return ids;
  }

  public List<ExecutionEvent> read(String workflowId, int limit) {
    if (workflowId == null || workflowId.trim().isEmpty()) {
      return Collections.emptyList();
    }
    if (limit <= 0) {
      limit = 200;
    }
    if (limit > 2000) {
      limit = 2000;
    }

    String safeWorkflowId = safeFileName(workflowId);
    Path file = baseDir.resolve(safeWorkflowId + ".jsonl");
    if (!Files.exists(file)) {
      return Collections.emptyList();
    }

    List<ExecutionEvent> events = new ArrayList<ExecutionEvent>();
    try {
      List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
      int start = Math.max(0, lines.size() - limit);
      for (int i = start; i < lines.size(); i++) {
        String line = lines.get(i);
        if (line == null || line.trim().isEmpty()) {
          continue;
        }
        try {
          ExecutionEvent e = parseLine(line);
          if (e == null || e.getType() == null) {
            continue;
          }
          events.add(e);
        } catch (Exception ignored) {
          // skip malformed lines
        }
      }
    } catch (Exception ignored) {
      return Collections.emptyList();
    }

    events.sort(Comparator.comparingLong(ExecutionEvent::getTimestampMs));
    return events;
  }

  public List<ExecutionEvent> readSession(String sessionId, int limit) {
    if (sessionId == null || sessionId.trim().isEmpty()) {
      return Collections.emptyList();
    }
    if (limit <= 0) {
      limit = 200;
    }
    if (limit > 2000) {
      limit = 2000;
    }

    String safeSessionId = safeFileName(sessionId);
    Path file = sessionBaseDir.resolve(safeSessionId + ".jsonl");
    if (!Files.exists(file)) {
      return Collections.emptyList();
    }

    List<ExecutionEvent> events = new ArrayList<ExecutionEvent>();
    try {
      List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
      int start = Math.max(0, lines.size() - limit);
      for (int i = start; i < lines.size(); i++) {
        String line = lines.get(i);
        if (line == null || line.trim().isEmpty()) {
          continue;
        }
        try {
          ExecutionEvent e = parseLine(line);
          if (e == null || e.getType() == null) continue;
          events.add(e);
        } catch (Exception ignored) {
          // skip malformed lines
        }
      }
    } catch (Exception ignored) {
      return Collections.emptyList();
    }

    events.sort(Comparator.comparingLong(ExecutionEvent::getTimestampMs));
    return events;
  }

  private ExecutionEvent parseLine(String line) throws Exception {
    if (line == null || line.trim().isEmpty()) {
      return null;
    }
    JsonNode root = objectMapper.readTree(line);
    if (root == null || !root.isObject()) {
      return null;
    }

    String type = root.path("type").asText("");
    if (type == null || type.trim().isEmpty()) {
      return null;
    }

    ExecutionEvent e = new ExecutionEvent();
    e.setWorkflowId(root.path("workflowId").asText(""));
    e.setTimestampMs(root.path("timestampMs").asLong(0L));
    try {
      e.setType(ExecutionEventType.valueOf(type));
    } catch (IllegalArgumentException ex) {
      e.setType(ExecutionEventType.ERROR);
    }
    if (!root.path("message").isMissingNode() && !root.path("message").isNull()) {
      e.setMessage(root.path("message").asText(""));
    }

    JsonNode payloadNode = root.path("payload");
    if (payloadNode != null && payloadNode.isObject()) {
      Map<String, Object> payload =
          objectMapper.convertValue(payloadNode, new TypeReference<Map<String, Object>>() {});
      if (payload != null) {
        e.setPayload(payload);
      }
    }

    return e;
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
