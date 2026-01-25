package com.abassistant.memory;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.model.EpisodicMemoryEntry;
import com.abassistant.memory.model.EvidenceRef;
import com.abassistant.memory.model.MiddleSummary;
import com.abassistant.memory.model.SessionMemory;
import com.abassistant.memory.model.SessionMemory.LastEventCursor;
import com.abassistant.memory.model.SessionMemory.SessionMessage;
import com.abassistant.memory.store.EpisodicMemoryStore;
import com.abassistant.memory.store.SessionMemoryStore;
import com.abassistant.planner.prompt.JsonExtractor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;

@Component
public class DefaultMemoryWriter implements MemoryWriter {
  private final MemoryProperties properties;
  private final SessionMemoryStore sessionStore;
  private final EpisodicMemoryStore episodicStore;
  private final ObjectProvider<LlmService> llmServiceProvider;
  private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<String, Object>();
  private final ConcurrentHashMap<String, SummaryState> summaryStates =
      new ConcurrentHashMap<String, SummaryState>();
  private final ObjectMapper objectMapper = new ObjectMapper();

  public DefaultMemoryWriter(
      MemoryProperties properties,
      SessionMemoryStore sessionStore,
      EpisodicMemoryStore episodicStore,
      ObjectProvider<LlmService> llmServiceProvider) {
    this.properties = properties;
    this.sessionStore = sessionStore;
    this.episodicStore = episodicStore;
    this.llmServiceProvider = llmServiceProvider;
  }

  @Override
  public void onEvent(ExecutionEvent event) {
    // 1) 快速失败：memory 未启用 / event 不完整 / 无法解析 sessionId
    if (!properties.isEnabled() || event == null || event.getWorkflowId() == null || event.getType() == null) {
      return;
    }
    String sessionId = SessionIdUtil.fromWorkflowId(event.getWorkflowId());
    if (sessionId.isEmpty()) {
      return;
    }

    // 2) 事件分流：哪些事件会影响 SessionMemory（对话+middleSummary），哪些会进入 EpisodicMemory（可检索片段）
    ExecutionEventType type = event.getType();
    boolean affectsSessionMemory =
        type == ExecutionEventType.USER_MESSAGE
            || type == ExecutionEventType.USER_REPLY_RECEIVED
            || type == ExecutionEventType.NEED_USER_INPUT
            || type == ExecutionEventType.COMPLETED
            || type == ExecutionEventType.ERROR;
    boolean affectsEpisodic =
        type == ExecutionEventType.PLAN_CREATED
            || type == ExecutionEventType.TOOL_RESULT
            || type == ExecutionEventType.NEED_USER_INPUT
            || type == ExecutionEventType.USER_REPLY_RECEIVED
            || type == ExecutionEventType.COMPLETED
            || type == ExecutionEventType.ERROR;

    // 不是 memory 关心的事件类型就直接忽略（例如：过细的步骤级事件等噪声事件）
    if (!affectsSessionMemory && !affectsEpisodic) {
      return;
    }

    // 3) 同一个 session 内的写入串行化：避免并发覆盖（一个 session 对应一个锁）
    Object lock = locks.computeIfAbsent(sessionId, k -> new Object());
    synchronized (lock) {
      boolean changed = false;
      SessionMemory memory = null;
      if (affectsSessionMemory) {
        // 3.1) SessionMemory 更新：只存对话消息（messages）+ middleSummary（不存工具结果）
        memory = loadOrInitSessionMemory(sessionId);
        if (type == ExecutionEventType.USER_MESSAGE || type == ExecutionEventType.USER_REPLY_RECEIVED) {
          // Try to get actual user message from payload first, fallback to event message
          String text = safeString(event.getPayload(), "message");
          if (text.isEmpty()) {
            text = safe(event.getMessage());
          }
          if (!text.isEmpty()) {
            appendMessage(memory, "user", text, event.getTimestampMs());
            if (type == ExecutionEventType.USER_REPLY_RECEIVED) {
              memory.getMiddleSummary().setPendingClarifications(new ArrayList<String>());
            }
            changed = true;
          }
        } else if (type == ExecutionEventType.NEED_USER_INPUT) {
          String question = safeString(event.getPayload(), "question");
          if (question.isEmpty()) {
            question = safe(event.getMessage());
          }
          if (!question.isEmpty()) {
            appendMessage(memory, "assistant", question, event.getTimestampMs());
            List<String> pending = new ArrayList<String>();
            pending.add(question);
            memory.getMiddleSummary().setPendingClarifications(pending);
            changed = true;
          }
        } else if (type == ExecutionEventType.COMPLETED) {
          String answer = safeString(event.getPayload(), "answer");
          if (answer.isEmpty()) {
            answer = safe(event.getMessage());
          }
          if (!answer.isEmpty()) {
            appendMessage(memory, "assistant", answer, event.getTimestampMs());
            memory.getMiddleSummary().setPendingClarifications(new ArrayList<String>());
            changed = true;
          }
        } else if (type == ExecutionEventType.ERROR) {
          String msg = safe(event.getMessage());
          if (!msg.isEmpty()) {
            appendMessage(memory, "system", msg, event.getTimestampMs());
            changed = true;
          }
        }
      }

      if (affectsEpisodic) {
        // 3.2) EpisodicMemory 追加：只保留可跨 workflow 复用的关键片段（append-only）
        EpisodicMemoryEntry entry = buildEpisodicEntry(sessionId, event);
        if (entry != null) {
          episodicStore.append(entry);
        }
      }

      if (memory != null) {
        // 3.3) 记录增量游标（用于未来从 EventLog 增量消费）并持久化 SessionMemory
        LastEventCursor cursor = new LastEventCursor();
        cursor.setWorkflowId(event.getWorkflowId());
        cursor.setTimestampMs(event.getTimestampMs());
        memory.setLastEventCursor(cursor);
        memory.setUpdatedAt(System.currentTimeMillis());
        if (changed) {
          memory.setVersion(memory.getVersion() + 1);
        }

        // 4) Middle Summary 生成策略：不对每条 event 都调用 LLM，而是按“批量 + 时间窗口”做压缩
        // - message 先全量 append 到 SessionMemory.messages
        // - 满足触发条件时，调用 LLM 用 existing middleSummary + 新增 messages 窗口生成新的 middleSummary
        if (changed) {
          SummaryState state = summaryStates.computeIfAbsent(sessionId, k -> new SummaryState());
          state.newMessagesSinceLastSummary = state.newMessagesSinceLastSummary + 1;

          if (shouldSummarize(sessionId, type, memory, state)) {
            List<SessionMessage> toCompress = selectMessagesToCompress(memory, type);
            MiddleSummary compiled =
                compileMiddleSummary(sessionId, memory.getMiddleSummary(), toCompress);
            if (compiled != null) {
              memory.setMiddleSummary(compiled);
              state.lastSummarizedAtMs = System.currentTimeMillis();
              state.newMessagesSinceLastSummary = 0;
              shrinkRecentAfterCompaction(memory);
            } else {
              enforceRecentBufferMax(memory);
            }
          } else {
            enforceRecentBufferMax(memory);
          }
        }

        sessionStore.upsert(memory);
      }
    }
  }

  private boolean shouldSummarize(
      String sessionId, ExecutionEventType type, SessionMemory memory, SummaryState state) {
    LlmService llmService = llmServiceProvider == null ? null : llmServiceProvider.getIfAvailable();
    if (!properties.isMiddleSummaryLlmEnabled() || llmService == null || !llmService.isEnabled()) {
      return false;
    }
    if (type == ExecutionEventType.NEED_USER_INPUT) {
      return false;
    }
    if (type == ExecutionEventType.COMPLETED && properties.isMiddleSummaryForceOnCompleted()) {
      return true;
    }

    int keep = Math.max(0, properties.getSessionRecentKeep());
    int recentSize = getRecentSize(memory);
    boolean summaryEmpty = isSummaryEmpty(memory == null ? null : memory.getMiddleSummary());
    if (!summaryEmpty && recentSize <= keep) {
      // 没有“中间可压缩段”（recent 还没超过保留窗口），不需要压缩。
      return false;
    }

    long now = System.currentTimeMillis();
    long minInterval = properties.getMiddleSummaryMinIntervalMs();
    if (minInterval > 0 && now - state.lastSummarizedAtMs < minInterval) {
      // If recent buffer already exceeds max, still allow summarization to enforce bounds.
      return getRecentSize(memory) >= Math.max(1, properties.getSessionRecentBufferMax());
    }

    if (getRecentSize(memory) >= Math.max(1, properties.getSessionRecentBufferMax())) {
      return true;
    }
    return state.newMessagesSinceLastSummary >= Math.max(1, properties.getMiddleSummaryMinNewMessages());
  }

  private MiddleSummary compileMiddleSummary(
      String sessionId, MiddleSummary existing, List<SessionMessage> newMessages) {
    if (newMessages == null || newMessages.isEmpty()) {
      return null;
    }
    LlmService llmService = llmServiceProvider == null ? null : llmServiceProvider.getIfAvailable();
    if (llmService == null || !llmService.isEnabled()) {
      return null;
    }
    int maxWindow = properties.getMiddleSummaryMaxWindowMessages();
    boolean summaryEmpty = isSummaryEmpty(existing);
    int preserveInitial = summaryEmpty ? Math.max(0, properties.getSessionInitialKeep()) : 0;
    List<SessionMessage> window = clampWindowPreservePrefix(newMessages, maxWindow, preserveInitial);

    String system =
        "You are a memory compiler for a chat agent.\n"
            + "Return ONLY valid JSON. No prose. No markdown.\n"
            + "Do NOT include chain-of-thought.";

    String existingJson = toJson(existing);
    String windowJson = toJson(window);

    String user =
        ""
            + "Update the session middle summary using the existing middle summary and the new messages window.\n"
            + "Keep it short and actionable.\n"
            + "\n"
            + "CONSTRAINTS:\n"
            + "- bullets: 6-10 items max, each <= 120 chars\n"
            + "- pendingClarifications: 0-5 items\n"
            + "- constraints: 0-10 items (include hard constraints and session scope/decisions, in natural language)\n"
            + "\n"
            + "INPUT:\n"
            + "sessionId: "
            + safe(sessionId)
            + "\n"
            + "existingMiddleSummary: "
            + (existingJson.isEmpty() ? "{}" : existingJson)
            + "\n"
            + "newMessages: "
            + windowJson
            + "\n"
            + "\n"
            + "OUTPUT JSON SCHEMA:\n"
            + "{\n"
            + "  \"bullets\": [\"...\"],\n"
            + "  \"pendingClarifications\": [\"...\"],\n"
            + "  \"constraints\": [\"...\"]\n"
            + "}";

    String raw = llmService.chatCompletions(system, user, "memory.middle_summary");
    if (raw == null || raw.trim().isEmpty()) {
      return null;
    }

    String json = JsonExtractor.extractFirstJsonObject(raw);
    if (json == null || json.trim().isEmpty()) {
      return null;
    }

    try {
      JsonNode root = objectMapper.readTree(json);
      MiddleSummary out = new MiddleSummary();
      out.setBullets(asStringList(root.path("bullets")));
      out.setPendingClarifications(asStringList(root.path("pendingClarifications")));
      out.setConstraints(asStringList(root.path("constraints")));
      return out;
    } catch (Exception ignored) {
      return null;
    }
  }

  private List<SessionMessage> selectMessagesToCompress(SessionMemory memory, ExecutionEventType type) {
    List<SessionMessage> out = new ArrayList<SessionMessage>();
    if (memory == null) {
      return out;
    }

    boolean summaryEmpty = isSummaryEmpty(memory.getMiddleSummary());
    if (summaryEmpty && memory.getInitialMessages() != null && !memory.getInitialMessages().isEmpty()) {
      out.addAll(memory.getInitialMessages());
    }

    List<SessionMessage> recent = memory.getRecentMessages();
    if (recent == null || recent.isEmpty()) {
      return out;
    }

    // 首次生成摘要时，把当前 recent 也一起喂给 LLM，避免只总结“前 3 条”导致摘要不完整。
    if (summaryEmpty) {
      out.addAll(recent);
      return out;
    }

    // On completion, allow compressing the whole recent buffer to land a more stable summary.
    if (type == ExecutionEventType.COMPLETED) {
      out.addAll(recent);
      return out;
    }

    int keep = Math.max(0, properties.getSessionRecentKeep());
    int compressCount = Math.max(0, recent.size() - keep);
    if (compressCount > 0) {
      out.addAll(recent.subList(0, compressCount));
    }
    return out;
  }

  private void shrinkRecentAfterCompaction(SessionMemory memory) {
    if (memory == null) {
      return;
    }
    List<SessionMessage> recent = memory.getRecentMessages();
    if (recent == null) {
      return;
    }
    int keep = Math.max(0, properties.getSessionRecentKeep());
    if (keep <= 0) {
      memory.setRecentMessages(new ArrayList<SessionMessage>());
      return;
    }
    if (recent.size() <= keep) {
      return;
    }
    memory.setRecentMessages(new ArrayList<SessionMessage>(recent.subList(recent.size() - keep, recent.size())));
  }

  private void enforceRecentBufferMax(SessionMemory memory) {
    if (memory == null) {
      return;
    }
    List<SessionMessage> recent = memory.getRecentMessages();
    if (recent == null) {
      return;
    }
    int max = properties.getSessionRecentBufferMax();
    if (max <= 0) {
      return;
    }
    if (recent.size() <= max) {
      return;
    }
    memory.setRecentMessages(new ArrayList<SessionMessage>(recent.subList(recent.size() - max, recent.size())));
  }

  private static int getRecentSize(SessionMemory memory) {
    if (memory == null || memory.getRecentMessages() == null) {
      return 0;
    }
    return memory.getRecentMessages().size();
  }

  private static boolean isSummaryEmpty(MiddleSummary summary) {
    if (summary == null) {
      return true;
    }
    if (summary.getBullets() != null && !summary.getBullets().isEmpty()) {
      return false;
    }
    if (summary.getPendingClarifications() != null && !summary.getPendingClarifications().isEmpty()) {
      return false;
    }
    if (summary.getConstraints() != null && !summary.getConstraints().isEmpty()) {
      return false;
    }
    return true;
  }

  private static List<SessionMessage> clampWindow(List<SessionMessage> in, int maxWindow) {
    if (in == null) {
      return new ArrayList<SessionMessage>();
    }
    if (maxWindow <= 0 || in.size() <= maxWindow) {
      return in;
    }
    return new ArrayList<SessionMessage>(in.subList(in.size() - maxWindow, in.size()));
  }

  private static List<SessionMessage> clampWindowPreservePrefix(
      List<SessionMessage> in, int maxWindow, int preservePrefix) {
    if (in == null) {
      return new ArrayList<SessionMessage>();
    }
    if (maxWindow <= 0 || in.size() <= maxWindow) {
      return in;
    }
    int prefix = Math.max(0, preservePrefix);
    if (prefix == 0) {
      return new ArrayList<SessionMessage>(in.subList(in.size() - maxWindow, in.size()));
    }
    if (prefix >= maxWindow) {
      return new ArrayList<SessionMessage>(in.subList(0, Math.min(maxWindow, in.size())));
    }
    List<SessionMessage> out = new ArrayList<SessionMessage>();
    out.addAll(in.subList(0, Math.min(prefix, in.size())));
    int tailKeep = maxWindow - out.size();
    out.addAll(in.subList(Math.max(out.size(), in.size() - tailKeep), in.size()));
    return out;
  }

  private static List<String> asStringList(JsonNode node) {
    List<String> out = new ArrayList<String>();
    if (node == null || !node.isArray()) {
      return out;
    }
    for (JsonNode n : node) {
      if (n != null && n.isTextual()) {
        String v = n.asText();
        if (v != null && !v.trim().isEmpty()) {
          out.add(v.trim());
        }
      }
    }
    return out;
  }

  private String toJson(Object value) {
    if (value == null) {
      return "";
    }
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception e) {
      return String.valueOf(value);
    }
  }

  private SessionMemory loadOrInitSessionMemory(String sessionId) {
    SessionMemory memory = sessionStore.get(sessionId);
    if (memory == null) {
      memory = new SessionMemory();
      memory.setOwnerId(sessionId);
      memory.setSessionId(sessionId);
      memory.setVersion(0);
      memory.setMiddleSummary(new MiddleSummary());
      memory.setMessagesFull(new ArrayList<SessionMessage>());
      memory.setInitialMessages(new ArrayList<SessionMessage>());
      memory.setRecentMessages(new ArrayList<SessionMessage>());
      return memory;
    }
    if (memory.getMiddleSummary() == null) {
      memory.setMiddleSummary(new MiddleSummary());
    }
    if (memory.getMessages() == null) {
      memory.setMessagesFull(new ArrayList<SessionMessage>());
    }
    if (memory.getInitialMessages() == null) {
      memory.setInitialMessages(new ArrayList<SessionMessage>());
    }
    if (memory.getRecentMessages() == null) {
      memory.setRecentMessages(new ArrayList<SessionMessage>());
    }
    return memory;
  }

  private void appendMessage(SessionMemory memory, String role, String text, long ts) {
    SessionMessage m = new SessionMessage();
    m.setRole(role);
    m.setText(text);
    m.setTs(ts);

    // Always keep raw full conversation in SessionMemory.messages (no evidenceRef).
    if (memory.getMessages() == null) {
      memory.setMessagesFull(new ArrayList<SessionMessage>());
    }
    memory.getMessages().add(m);

    int initialKeep = Math.max(0, properties.getSessionInitialKeep());
    if (memory.getInitialMessages().size() < initialKeep) {
      memory.getInitialMessages().add(m);
      return;
    }
    memory.getRecentMessages().add(m);
  }

  private EpisodicMemoryEntry buildEpisodicEntry(String sessionId, ExecutionEvent event) {
    if (event == null || event.getType() == null) {
      return null;
    }
    ExecutionEventType type = event.getType();
    EpisodicMemoryEntry entry = new EpisodicMemoryEntry();
    entry.setId("epi_" + UUID.randomUUID());
    entry.setOwnerId(sessionId);
    entry.setSessionId(sessionId);
    entry.setWorkflowId(event.getWorkflowId());
    entry.setCreatedAt(event.getTimestampMs());
    entry.setEventType(type.name());
    entry.setImportance(0.5);

    EvidenceRef evidenceRef = new EvidenceRef();
    evidenceRef.setEventType(type.name());

    if (type == ExecutionEventType.PLAN_CREATED) {
      evidenceRef.setSourceType("SYSTEM");
      Object planObj = event.getPayload() == null ? null : event.getPayload().get("plan");
      JsonNode planNode = planObj == null ? null : objectMapper.valueToTree(planObj);

      String goal = planNode == null ? "" : safe(planNode.path("goal").asText(""));
      String planId = planNode == null ? "" : safe(planNode.path("id").asText(""));
      String summary = "plan created" + (planId.isEmpty() ? "" : (" id=" + planId)) + (goal.isEmpty() ? "" : (": " + truncate(goal, 240)));

      entry.setImportance(0.7);
      entry.setText(summary);

      Map<String, Object> ref = new HashMap<String, Object>();
      ref.put("workflowId", event.getWorkflowId());
      if (planId != null && !planId.isEmpty()) {
        ref.put("planId", planId);
      }
      evidenceRef.setRef(ref);
      entry.setEvidenceRef(evidenceRef);
      return entry;
    }

    if (type == ExecutionEventType.TOOL_RESULT) {
      evidenceRef.setSourceType("TOOL");
      String toolName = safeString(event.getPayload(), "toolName");
      String stepId = safeString(event.getPayload(), "stepId");
      entry.setStepId(stepId);

      Map<String, Object> result = safeMap(event.getPayload(), "result");
      String rawRef = safeString(result, "rawRef");
      String query = safeString(result, "query");
      String provider = safeString(result, "provider");
      String summary =
          "tool="
              + (toolName.isEmpty() ? "unknown" : toolName)
              + (provider.isEmpty() ? "" : (" provider=" + provider))
              + (query.isEmpty() ? "" : (" query=" + truncate(query, 80)))
              + (rawRef.isEmpty() ? "" : (" rawRef=" + rawRef));
      entry.setText(summary);

      Map<String, Object> ref = new HashMap<String, Object>();
      if (!toolName.isEmpty()) {
        ref.put("toolName", toolName);
      }
      if (!stepId.isEmpty()) {
        ref.put("stepId", stepId);
      }
      if (!rawRef.isEmpty()) {
        ref.put("rawRef", rawRef);
      }
      evidenceRef.setRef(ref);
      entry.setEvidenceRef(evidenceRef);
      return entry;
    }

    if (type == ExecutionEventType.NEED_USER_INPUT) {
      evidenceRef.setSourceType("SYSTEM");
      String question = safeString(event.getPayload(), "question");
      if (question.isEmpty()) {
        question = safe(event.getMessage());
      }
      if (question.isEmpty()) {
        return null;
      }
      entry.setImportance(0.9);
      entry.setText("need user input: " + truncate(question, 240));
      Map<String, Object> ref = new HashMap<String, Object>();
      ref.put("workflowId", event.getWorkflowId());
      evidenceRef.setRef(ref);
      entry.setEvidenceRef(evidenceRef);
      return entry;
    }

    if (type == ExecutionEventType.USER_REPLY_RECEIVED) {
      evidenceRef.setSourceType("USER");
      String reply = safe(event.getMessage());
      if (reply.isEmpty()) {
        return null;
      }
      entry.setImportance(0.6);
      entry.setText("user follow-up: " + truncate(reply, 240));
      Map<String, Object> ref = new HashMap<String, Object>();
      ref.put("workflowId", event.getWorkflowId());
      evidenceRef.setRef(ref);
      entry.setEvidenceRef(evidenceRef);
      return entry;
    }

    if (type == ExecutionEventType.COMPLETED) {
      evidenceRef.setSourceType("SYSTEM");
      String answer = safeString(event.getPayload(), "answer");
      if (answer.isEmpty()) {
        answer = safe(event.getMessage());
      }
      entry.setText("completed: " + truncate(answer, 240));
      Map<String, Object> ref = new HashMap<String, Object>();
      ref.put("workflowId", event.getWorkflowId());
      evidenceRef.setRef(ref);
      entry.setEvidenceRef(evidenceRef);
      return entry;
    }

    if (type == ExecutionEventType.ERROR) {
      evidenceRef.setSourceType("SYSTEM");
      String msg = safe(event.getMessage());
      if (msg.isEmpty()) {
        return null;
      }
      entry.setImportance(0.4);
      entry.setText("error: " + truncate(msg, 240));
      Map<String, Object> ref = new HashMap<String, Object>();
      ref.put("workflowId", event.getWorkflowId());
      evidenceRef.setRef(ref);
      entry.setEvidenceRef(evidenceRef);
      return entry;
    }

    return null;
  }

  private static String safeString(Map<String, Object> map, String key) {
    if (map == null || key == null) {
      return "";
    }
    Object v = map.get(key);
    if (v == null) {
      return "";
    }
    String s = String.valueOf(v);
    return safe(s);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> safeMap(Map<String, Object> map, String key) {
    if (map == null || key == null) {
      return new HashMap<String, Object>();
    }
    Object v = map.get(key);
    if (v instanceof Map) {
      return (Map<String, Object>) v;
    }
    return new HashMap<String, Object>();
  }

  private static String safe(String value) {
    return value == null ? "" : value.trim();
  }

  private static String truncate(String value, int max) {
    String v = safe(value);
    if (max <= 0 || v.length() <= max) {
      return v;
    }
    return v.substring(0, max) + "...";
  }

  private static class SummaryState {
    private long lastSummarizedAtMs;
    private int newMessagesSinceLastSummary;
  }
}
