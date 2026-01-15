package com.abassistant.executor.event;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import org.springframework.stereotype.Component;

@Component
public class InMemoryExecutionEventBus implements ExecutionEventBus {
  private final ConcurrentHashMap<String, CopyOnWriteArrayList<LinkedBlockingQueue<ExecutionEvent>>> subscribers =
      new ConcurrentHashMap<String, CopyOnWriteArrayList<LinkedBlockingQueue<ExecutionEvent>>>();

  @Override
  public void publish(ExecutionEvent event) {
    if (event == null || event.getWorkflowId() == null) {
      return;
    }
    CopyOnWriteArrayList<LinkedBlockingQueue<ExecutionEvent>> subs = subscribers.get(event.getWorkflowId());
    if (subs == null || subs.isEmpty()) {
      return;
    }
    for (LinkedBlockingQueue<ExecutionEvent> q : subs) {
      if (q != null) {
        q.offer(event);
      }
    }
  }

  @Override
  public BlockingQueue<ExecutionEvent> subscribe(String workflowId) {
    if (workflowId == null) {
      return new LinkedBlockingQueue<ExecutionEvent>();
    }
    LinkedBlockingQueue<ExecutionEvent> queue = new LinkedBlockingQueue<ExecutionEvent>();
    subscribers.computeIfAbsent(workflowId, id -> new CopyOnWriteArrayList<LinkedBlockingQueue<ExecutionEvent>>());
    CopyOnWriteArrayList<LinkedBlockingQueue<ExecutionEvent>> subs = subscribers.get(workflowId);
    if (subs != null) {
      subs.add(queue);
    }
    return queue;
  }

  @Override
  public void unsubscribe(String workflowId, BlockingQueue<ExecutionEvent> queue) {
    if (workflowId == null || queue == null) {
      return;
    }
    CopyOnWriteArrayList<LinkedBlockingQueue<ExecutionEvent>> subs = subscribers.get(workflowId);
    if (subs == null || subs.isEmpty()) {
      return;
    }
    subs.remove(queue);
    if (subs.isEmpty()) {
      subscribers.remove(workflowId);
    }
  }

  @Override
  public void close(String workflowId) {
    if (workflowId == null) {
      return;
    }
    subscribers.remove(workflowId);
  }
}
