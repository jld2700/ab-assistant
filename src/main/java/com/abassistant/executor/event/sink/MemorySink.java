package com.abassistant.executor.event.sink;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.event.ExecutionContextHolder;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventSink;
import com.abassistant.memory.MemoryWriter;
import com.abassistant.memory.SessionIdUtil;
import org.springframework.stereotype.Component;

/**
 * Memory sink: derive SessionMemory/EpisodicMemory from the event stream.
 *
 * <p>This is intentionally best-effort (memory should never break the main execution).
 */
@Component
public class MemorySink implements ExecutionEventSink {
  private final MemoryWriter writer;
  private final MemoryProperties properties;

  public MemorySink(MemoryWriter writer, MemoryProperties properties) {
    this.writer = writer;
    this.properties = properties;
  }

  @Override
  public void handle(ExecutionEvent event) {
    if (event == null || writer == null || properties == null || !properties.isEnabled()) {
      return;
    }

    // Best-effort: set thread-local context so cross-cutting logging (e.g. LLM prompt events) can
    // be attributed to the current workflow/session while memory compilation runs.
    String workflowId = event.getWorkflowId();
    String sessionId = workflowId == null ? null : SessionIdUtil.fromWorkflowId(workflowId);
    ExecutionContextHolder.set(workflowId, sessionId);
    try {
      writer.onEvent(event);
    } finally {
      ExecutionContextHolder.clear();
    }
  }
}
