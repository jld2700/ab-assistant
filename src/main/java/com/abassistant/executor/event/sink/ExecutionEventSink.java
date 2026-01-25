package com.abassistant.executor.event.sink;

import com.abassistant.executor.event.ExecutionEvent;

/**
 * A sink consumes {@link ExecutionEvent} and handles it as a side effect (fanout, persistence, etc.).
 *
 * <p>Sinks should be best-effort and must not throw to avoid breaking workflow execution.
 */
public interface ExecutionEventSink {
  void handle(ExecutionEvent event);
}

