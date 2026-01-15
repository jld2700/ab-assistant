package com.abassistant.memory;

import com.abassistant.executor.event.ExecutionEvent;

public interface MemoryWriter {
  void onEvent(ExecutionEvent event);
}

