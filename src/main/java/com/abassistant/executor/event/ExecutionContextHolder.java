package com.abassistant.executor.event;

/**
 * Thread-local execution context for attaching workflow/session metadata to cross-cutting concerns
 * (e.g. LLM call logging).
 *
 * <p>Best-effort: if not set, downstream components should behave normally without relying on it.
 */
public final class ExecutionContextHolder {
  private static final ThreadLocal<ExecutionContext> CTX = new ThreadLocal<ExecutionContext>();

  private ExecutionContextHolder() {}

  public static void set(String workflowId, String sessionId) {
    ExecutionContext ctx = new ExecutionContext();
    ctx.workflowId = workflowId;
    ctx.sessionId = sessionId;
    CTX.set(ctx);
  }

  public static String workflowId() {
    ExecutionContext ctx = CTX.get();
    return ctx == null ? null : ctx.workflowId;
  }

  public static String sessionId() {
    ExecutionContext ctx = CTX.get();
    return ctx == null ? null : ctx.sessionId;
  }

  public static void clear() {
    CTX.remove();
  }

  private static final class ExecutionContext {
    private String workflowId;
    private String sessionId;
  }
}

