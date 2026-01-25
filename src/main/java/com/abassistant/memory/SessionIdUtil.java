package com.abassistant.memory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public final class SessionIdUtil {
  private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final String WORKFLOW_PREFIX = "workflow-";

  private SessionIdUtil() {}

  /**
   * Build workflow ID from session ID.
   * Format: workflow-{sessionId}-{yyyy-MM-dd}-v2
   * Added -v2 suffix to break compatibility with old workflows.
   */
  public static String toWorkflowId(String sessionId) {
    if (sessionId == null || sessionId.trim().isEmpty()) {
      return "";
    }
    String sanitized = sessionId.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
    String date = LocalDate.now().format(DATE_FORMATTER);
    return WORKFLOW_PREFIX + sanitized + "-" + date + "-v2";
  }

  /**
   * Extract session ID from workflow ID.
   * Format: workflow-{sessionId}-{yyyy-MM-dd}-v2
   */
  public static String fromWorkflowId(String workflowId) {
    if (workflowId == null) {
      return "";
    }
    String v = workflowId.trim();
    if (v.isEmpty() || !v.startsWith(WORKFLOW_PREFIX)) {
      return "";
    }

    // Remove prefix
    String rest = v.substring(WORKFLOW_PREFIX.length());

    // Remove version suffix if present (-v2, -v3, etc.)
    int versionIndex = rest.lastIndexOf("-v");
    if (versionIndex > 0) {
      String versionPart = rest.substring(versionIndex + 2); // Skip "-v"
      if (versionPart.matches("\\d+")) {
        rest = rest.substring(0, versionIndex);
      }
    }

    // Find date suffix (format: yyyy-MM-dd, 10 characters)
    // The date is at the end, preceded by a dash
    int lastDashIndex = rest.lastIndexOf("-");
    if (lastDashIndex > 0 && rest.length() - lastDashIndex - 1 == 10) {
      // Check if the suffix looks like a date (yyyy-MM-dd)
      String datePart = rest.substring(lastDashIndex + 1);
      if (datePart.matches("\\d{4}-\\d{2}-\\d{2}")) {
        // Return session ID (everything before the date)
        return rest.substring(0, lastDashIndex);
      }
    }

    // Fallback: return the whole string after prefix
    return rest;
  }
}
