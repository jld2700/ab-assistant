package com.abassistant.controller.debug;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventPublisher;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.MemoryService;
import com.abassistant.memory.model.EpisodicMemoryEntry;
import com.abassistant.memory.model.MemoryContext;
import com.abassistant.memory.model.SessionMemory;
import com.abassistant.memory.store.EpisodicMemoryStore;
import com.abassistant.memory.store.SessionMemoryStore;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Debug endpoints to generate and inspect Memory artifacts.
 *
 * <p>This is intended for local development only.
 */
@CrossOrigin(origins = "*")
@RestController
public class MemoryDebugController {
  private final ExecutionEventPublisher eventPublisher;
  private final SessionMemoryStore sessionStore;
  private final EpisodicMemoryStore episodicStore;
  private final MemoryService memoryService;
  private final MemoryProperties memoryProperties;
  private final LlmService llmService;

  public MemoryDebugController(
      ExecutionEventPublisher eventPublisher,
      SessionMemoryStore sessionStore,
      EpisodicMemoryStore episodicStore,
      MemoryService memoryService,
      MemoryProperties memoryProperties,
      LlmService llmService) {
    this.eventPublisher = eventPublisher;
    this.sessionStore = sessionStore;
    this.episodicStore = episodicStore;
    this.memoryService = memoryService;
    this.memoryProperties = memoryProperties;
    this.llmService = llmService;
  }

  @PostMapping(path = "/api/debug/memory/example")
  public Map<String, Object> generateExample(
      @RequestParam(value = "sessionId", required = false) String sessionId,
      @RequestParam(value = "turns", required = false, defaultValue = "12") int turns,
      @RequestParam(value = "topic", required = false, defaultValue = "排查生产 API p95 延迟升高") String topic) {
    if (turns <= 0) {
      turns = 12;
    }
    if (turns > 50) {
      turns = 50;
    }

    boolean llmEnabled = llmService != null && llmService.isEnabled();

    String sid = safeId(sessionId);
    if (sid.isEmpty()) {
      sid = "memdemo-" + UUID.randomUUID().toString().replaceAll("[^a-zA-Z0-9]", "").substring(0, 8);
    }
    String workflowId = "chat-" + sid;

    // A realistic pattern for this project:
    // - USER_MESSAGE: user input
    // - NEED_USER_INPUT: assistant asks a clarifying question
    // - USER_REPLY_RECEIVED: user follow-up
    // - COMPLETED: final answer (also triggers middle summary compaction by default)
    eventPublisher.emit(ExecutionEvent.of(workflowId, ExecutionEventType.USER_MESSAGE, topic));

    for (int i = 1; i <= turns; i++) {
      ExecutionEvent ask = ExecutionEvent.of(workflowId, ExecutionEventType.NEED_USER_INPUT, "need user input");
      ask.getPayload().put("question", "补充一下第 " + i + " 个信息：你当前的 p95/p99、错误率、以及最近是否发布过？");
      eventPublisher.emit(ask);

      ExecutionEvent reply =
          ExecutionEvent.of(workflowId, ExecutionEventType.USER_REPLY_RECEIVED, "第 " + i + " 次补充：p95=480ms, p99=3.2s, 最近发布过");
      eventPublisher.emit(reply);
    }

    ExecutionEvent done = ExecutionEvent.of(workflowId, ExecutionEventType.COMPLETED, "completed");
    done.getPayload().put("answer", "结论：优先排查连接池与慢查询；建议采集 HikariCP 指标并抓慢查询样本。");
    eventPublisher.emit(done);

    SessionMemory memory = sessionStore.get(sid);
    MemoryContext ctx = memoryService.buildMemoryContext(sid, topic);

    Map<String, Object> out = new HashMap<String, Object>();
    out.put("llmEnabled", llmEnabled);
    if (!llmEnabled) {
      out.put(
          "warning",
          "LLM is not enabled/configured (llm.enabled=true + apiKey/baseUrl/model). middleSummary compaction will be skipped.");
    }
    out.put("workflowId", workflowId);
    out.put("sessionId", sid);
    out.put("memoryDir", memoryProperties.getDir());
    out.put("sessionMemoryFile", sessionMemoryFile(sid).toString());
    out.put("episodicFile", episodicFile(sid).toString());
    if (memory != null) {
      out.put("messagesCount", memory.getMessages() == null ? 0 : memory.getMessages().size());
      out.put("initialCount", memory.getInitialMessages() == null ? 0 : memory.getInitialMessages().size());
      out.put("recentCount", memory.getRecentMessages() == null ? 0 : memory.getRecentMessages().size());
      out.put("middleSummary", memory.getMiddleSummary());
    }
    out.put("memoryContext", ctx);
    return out;
  }

  @GetMapping(path = "/api/debug/memory/session")
  public SessionMemory getSession(@RequestParam("sessionId") String sessionId) {
    String sid = safeId(sessionId);
    if (sid.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sessionId is required");
    }
    SessionMemory memory = sessionStore.get(sid);
    if (memory == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "session memory not found");
    }
    return memory;
  }

  @GetMapping(path = "/api/debug/memory/context")
  public MemoryContext getContext(
      @RequestParam("sessionId") String sessionId,
      @RequestParam(value = "query", required = false, defaultValue = "") String query) {
    String sid = safeId(sessionId);
    if (sid.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sessionId is required");
    }
    return memoryService.buildMemoryContext(sid, query);
  }

  @GetMapping(path = "/api/debug/memory/episodic")
  public List<EpisodicMemoryEntry> episodic(
      @RequestParam("sessionId") String sessionId,
      @RequestParam(value = "q", required = false, defaultValue = "") String query,
      @RequestParam(value = "limit", required = false, defaultValue = "50") int limit) {
    String sid = safeId(sessionId);
    if (sid.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sessionId is required");
    }
    if (limit <= 0) {
      limit = 50;
    }
    if (limit > 200) {
      limit = 200;
    }
    return episodicStore.search(sid, query, limit);
  }

  private Path sessionMemoryFile(String sessionId) {
    return Paths.get(memoryProperties.getDir(), "sessions", safeId(sessionId) + ".json");
  }

  private Path episodicFile(String sessionId) {
    return Paths.get(memoryProperties.getDir(), "episodic", safeId(sessionId) + ".jsonl");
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
