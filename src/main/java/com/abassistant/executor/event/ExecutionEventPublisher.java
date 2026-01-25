package com.abassistant.executor.event;

import com.abassistant.executor.event.sink.ExecutionEventSink;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Single entry point for emitting {@link ExecutionEvent}s.
 *
 * <p>The event is fanned out to all configured {@link ExecutionEventSink}s (realtime, persistence,
 * memory, etc.). Each sink is isolated; failures are logged and ignored.
 */
@Component
public class ExecutionEventPublisher {
  private static final Logger log = LoggerFactory.getLogger(ExecutionEventPublisher.class);

  private final List<ExecutionEventSink> sinks;

  public ExecutionEventPublisher(List<ExecutionEventSink> sinks) {
    this.sinks = sinks;
  }

  public void emit(ExecutionEvent event) {
    if (event == null || sinks == null || sinks.isEmpty()) {
      return;
    }
    // Reduce noise: THINK events are internal UI hints and are intentionally not persisted or streamed.
    if (event.getType() == ExecutionEventType.THINK) {
      return;
    }
    for (ExecutionEventSink sink : sinks) {
      if (sink == null) {
        continue;
      }
      try {
        sink.handle(event);
      } catch (Exception e) {
        // Best-effort: do not break workflow execution because a sink failed.
        log.debug("execution event sink failed: {} {}", sink.getClass().getName(), e.getMessage());
      }
    }
  }
}
