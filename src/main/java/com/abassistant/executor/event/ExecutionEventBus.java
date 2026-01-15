package com.abassistant.executor.event;

import java.util.concurrent.BlockingQueue;

public interface ExecutionEventBus {
  void publish(ExecutionEvent event);

  BlockingQueue<ExecutionEvent> subscribe(String workflowId);

  void unsubscribe(String workflowId, BlockingQueue<ExecutionEvent> queue);

  void close(String workflowId);
}
