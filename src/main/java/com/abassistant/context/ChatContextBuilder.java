package com.abassistant.context;

import com.abassistant.planner.model.ChatRequest;
import java.util.HashMap;
import java.util.Map;

public final class ChatContextBuilder {
  private ChatContextBuilder() {}

  public static ChatRequest mergeForContinuation(
      ChatRequest current,
      String initialMessage,
      String messageForExecution,
      String lastUserReply,
      Map<String, Object> incomingContext,
      Map<String, Object> incomingMetadata) {
    ChatRequest out = new ChatRequest();
    if (current != null) {
      out.setSessionId(current.getSessionId());
    }
    out.setMessage(safe(messageForExecution));
    out.setContext(mergeContext(current == null ? null : current.getContext(), initialMessage, lastUserReply, incomingContext));
    out.setMetadata(mergeMap(current == null ? null : current.getMetadata(), incomingMetadata));
    return out;
  }

  private static Map<String, Object> mergeContext(
      Map<String, Object> base,
      String initialMessage,
      String lastUserReply,
      Map<String, Object> incoming) {
    Map<String, Object> merged = mergeMap(base, incoming);
    String baseMessage = safe(initialMessage);
    if (!baseMessage.isEmpty()) {
      merged.put("initialMessage", baseMessage);
    }
    String reply = safe(lastUserReply);
    if (!reply.isEmpty()) {
      merged.put("lastUserReply", reply);
    }
    return merged;
  }

  private static Map<String, Object> mergeMap(Map<String, Object> base, Map<String, Object> incoming) {
    Map<String, Object> merged = base == null ? new HashMap<String, Object>() : new HashMap<String, Object>(base);
    if (incoming != null && !incoming.isEmpty()) {
      merged.putAll(incoming);
    }
    return merged;
  }

  private static String safe(String value) {
    return value == null ? "" : value.trim();
  }
}

