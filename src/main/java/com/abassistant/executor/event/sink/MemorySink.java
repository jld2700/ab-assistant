package com.abassistant.executor.event.sink;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.memory.MemoryWriter;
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

    writer.onEvent(event);
  }
}
