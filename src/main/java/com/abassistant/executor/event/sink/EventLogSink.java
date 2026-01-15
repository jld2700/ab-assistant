package com.abassistant.executor.event.sink;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventSink;
import com.abassistant.executor.storage.FileExecutionEventLog;
import com.abassistant.memory.SessionIdUtil;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Persistence sink: append events to JSONL logs.
 *
 * <p>Writes two views:
 *
 * <ul>
 *   <li>workflow log: {@code data/executions/{workflowId}.jsonl}
 *   <li>session log: {@code data/sessions/{sessionId}.jsonl} (derived from workflowId)
 * </ul>
 */
@Component
public class EventLogSink implements ExecutionEventSink {
  private final FileExecutionEventLog workflowLog;
  private final SessionExecutionEventLog sessionLog;
  private final ConcurrentHashMap<String, Object> sessionLocks = new ConcurrentHashMap<String, Object>();

  public EventLogSink(FileExecutionEventLog workflowLog, SessionExecutionEventLog sessionLog) {
    this.workflowLog = workflowLog;
    this.sessionLog = sessionLog;
  }

  @Override
  public void handle(ExecutionEvent event) {
    if (event == null) {
      return;
    }
    if (workflowLog != null) {
      workflowLog.append(event);
    }

    if (sessionLog == null || event.getWorkflowId() == null) {
      return;
    }

    String sessionId = SessionIdUtil.fromWorkflowId(event.getWorkflowId());
    if (sessionId == null || sessionId.trim().isEmpty()) {
      return;
    }

    Object lock = sessionLocks.computeIfAbsent(sessionId, k -> new Object());
    synchronized (lock) {
      sessionLog.append(sessionId, event);
    }
  }
}
