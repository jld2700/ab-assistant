package com.abassistant.executor.event.sink;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventBus;
import com.abassistant.executor.event.ExecutionEventSink;
import org.springframework.stereotype.Component;

/** Realtime sink: fan out events to in-memory subscribers (SSE). */
@Component
public class ExecutionEventBusSink implements ExecutionEventSink {
  private final ExecutionEventBus bus;

  public ExecutionEventBusSink(ExecutionEventBus bus) {
    this.bus = bus;
  }

  @Override
  public void handle(ExecutionEvent event) {
    if (bus == null || event == null) {
      return;
    }
    bus.publish(event);
  }
}

