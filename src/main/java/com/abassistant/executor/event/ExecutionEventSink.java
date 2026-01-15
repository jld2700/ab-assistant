package com.abassistant.executor.event;

/**
 * A sink consumes {@link ExecutionEvent} and handles it as a side effect (fanout, persistence, etc.).
 *
 * <p>Sinks should be best-effort and must not throw to avoid breaking workflow execution.
 */
public interface ExecutionEventSink {
  void handle(ExecutionEvent event);
}

