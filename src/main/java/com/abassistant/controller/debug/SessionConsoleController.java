package com.abassistant.controller.debug;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.storage.ExecutionEventLogReader;
import com.abassistant.memory.SessionIdUtil;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Session-centric debug console: list sessions, list workflows within a session, and provide a
 * simple UI redirect.
 */
@CrossOrigin(origins = "*")
@RestController
public class SessionConsoleController {
  private final MemoryProperties memoryProperties;
  private final ExecutionEventLogReader eventLogReader;
  private final String eventLogDir;

  public SessionConsoleController(
      MemoryProperties memoryProperties,
      ExecutionEventLogReader eventLogReader,
      @Value("${executor.eventLogDir:data/executions}") String eventLogDir) {
    this.memoryProperties = memoryProperties;
    this.eventLogReader = eventLogReader;
    this.eventLogDir = eventLogDir == null ? "data/executions" : eventLogDir.trim();
  }

  @GetMapping(path = "/debug/sessions")
  public ResponseEntity<Void> uiRedirect() {
    HttpHeaders headers = new HttpHeaders();
    headers.setLocation(java.net.URI.create("/debug/sessions/index.html"));
    return new ResponseEntity<Void>(headers, HttpStatus.FOUND);
  }

  @GetMapping(path = "/api/debug/sessions", produces = MediaType.APPLICATION_JSON_VALUE)
  public List<Map<String, Object>> listSessions() {
    Path dir = Paths.get(memoryProperties.getDir(), "sessions");
    if (!Files.exists(dir)) {
      return Collections.emptyList();
    }

    List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
      for (Path path : stream) {
        String name = path.getFileName().toString();
        if (!name.endsWith(".json")) {
          continue;
        }
        String sessionId = name.substring(0, name.length() - ".json".length());
        long updatedAt = 0L;
        try {
          updatedAt = Files.getLastModifiedTime(path).toMillis();
        } catch (Exception ignored) {
          updatedAt = 0L;
        }

        Map<String, Object> item = new HashMap<String, Object>();
        item.put("sessionId", sessionId);
        item.put("updatedAtMs", updatedAt);
        out.add(item);
      }
    } catch (Exception ignored) {
      return Collections.emptyList();
    }

    out.sort(
        Comparator.comparingLong((Map<String, Object> m) -> ((Number) m.get("updatedAtMs")).longValue())
            .reversed());
    return out;
  }

  @GetMapping(path = "/api/debug/sessions/workflows", produces = MediaType.APPLICATION_JSON_VALUE)
  public List<String> listWorkflows(@RequestParam("sessionId") String sessionId) {
    String sid = safeId(sessionId);
    if (sid.isEmpty()) {
      return Collections.emptyList();
    }
    List<String> all = eventLogReader.listWorkflows();
    if (all == null || all.isEmpty()) {
      return Collections.emptyList();
    }
    List<String> out = new ArrayList<String>();
    for (String wf : all) {
      if (wf == null || wf.trim().isEmpty()) {
        continue;
      }
      String derived = SessionIdUtil.fromWorkflowId(wf);
      if (sid.equals(derived)) {
        out.add(wf);
      }
    }
    Collections.sort(out);
    return out;
  }

  @GetMapping(path = "/api/debug/sessions/paths", produces = MediaType.APPLICATION_JSON_VALUE)
  public Map<String, Object> paths(
      @RequestParam("sessionId") String sessionId,
      @RequestParam(value = "workflowId", required = false) String workflowId) {
    String sid = safeId(sessionId);
    String wid = workflowId == null ? "" : workflowId.trim();

    Map<String, Object> out = new HashMap<String, Object>();
    out.put("sessionId", sid);
    out.put("workflowId", wid);
    out.put("memoryDir", memoryProperties.getDir());
    out.put("eventLogDir", eventLogDir);
    out.put("sessionMemoryFile", Paths.get(memoryProperties.getDir(), "sessions", sid + ".json").toString());
    out.put("episodicFile", Paths.get(memoryProperties.getDir(), "episodic", sid + ".jsonl").toString());
    if (!wid.isEmpty()) {
      out.put("workflowEventLogFile", Paths.get(eventLogDir, safeId(wid) + ".jsonl").toString());
    }
    return out;
  }

  private static String safeId(String value) {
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

