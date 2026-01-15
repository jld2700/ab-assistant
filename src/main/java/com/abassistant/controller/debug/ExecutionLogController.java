package com.abassistant.controller.debug;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.storage.ExecutionEventLogReader;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@CrossOrigin(origins = "*")
@RestController
public class ExecutionLogController {
  private final ExecutionEventLogReader reader;

  public ExecutionLogController(ExecutionEventLogReader reader) {
    this.reader = reader;
  }

  @GetMapping(path = "/debug/event-logs")
  public ResponseEntity<Void> uiRedirect() {
    HttpHeaders headers = new HttpHeaders();
    headers.setLocation(java.net.URI.create("/debug/event-logs/index.html"));
    return new ResponseEntity<Void>(headers, HttpStatus.FOUND);
  }

  @GetMapping(path = "/api/debug/event-logs", produces = MediaType.APPLICATION_JSON_VALUE)
  public List<String> list() {
    return reader.listWorkflows();
  }

  @GetMapping(path = "/api/debug/event-logs/read", produces = MediaType.APPLICATION_JSON_VALUE)
  public List<ExecutionEvent> read(
      @RequestParam("workflowId") String workflowId,
      @RequestParam(value = "limit", required = false, defaultValue = "200") int limit) {
    return reader.read(workflowId, limit);
  }

  @GetMapping(path = "/api/debug/session-logs/read", produces = MediaType.APPLICATION_JSON_VALUE)
  public List<ExecutionEvent> readSession(
      @RequestParam("sessionId") String sessionId,
      @RequestParam(value = "limit", required = false, defaultValue = "200") int limit) {
    return reader.readSession(sessionId, limit);
  }
}
