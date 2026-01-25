package com.abassistant.executor.event.sink;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.storage.FileExecutionEventLog;
import org.springframework.stereotype.Component;

/**
 * Persistence sink: append events to JSONL logs.
 *
 * <p>Writes workflow execution log: {@code data/executions/{workflowId}.jsonl}
 */
@Component
public class EventLogSink implements ExecutionEventSink {
  private final FileExecutionEventLog workflowLog;

  public EventLogSink(FileExecutionEventLog workflowLog) {
    this.workflowLog = workflowLog;
  }

  @Override
  public void handle(ExecutionEvent event) {
    if (event == null || workflowLog == null) {
      return;
    }
    workflowLog.append(event);
  }
}
