package com.abassistant.executor.storage;

import com.abassistant.executor.event.ExecutionEvent;

public interface ExecutionEventLog {
  void append(ExecutionEvent event);
}

