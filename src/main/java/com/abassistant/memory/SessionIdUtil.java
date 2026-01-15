package com.abassistant.memory;

public final class SessionIdUtil {
  private SessionIdUtil() {}

  public static String fromWorkflowId(String workflowId) {
    if (workflowId == null) {
      return "";
    }
    String v = workflowId.trim();
    if (v.isEmpty()) {
      return "";
    }
    if (v.startsWith("chat-") && v.length() > "chat-".length()) {
      String rest = v.substring("chat-".length());
      int idx = rest.indexOf("--");
      if (idx > 0) {
        return rest.substring(0, idx);
      }
      return rest;
    }
    return v;
  }
}
