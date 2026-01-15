package com.abassistant.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.model.EpisodicMemoryEntry;
import com.abassistant.memory.model.SessionMemory;
import com.abassistant.memory.store.EpisodicMemoryStore;
import com.abassistant.memory.store.SessionMemoryStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;

class DefaultMemoryWriterTests {
  @Test
  void buildsSessionMessagesFromUserAndCompletedEvents() {
    MemoryProperties props = new MemoryProperties();
    props.setEnabled(true);

    InMemorySessionStore sessionStore = new InMemorySessionStore();
    InMemoryEpisodicStore episodicStore = new InMemoryEpisodicStore();
    LlmService llmService = Mockito.mock(LlmService.class);
    Mockito.when(llmService.isEnabled()).thenReturn(false);
    DefaultMemoryWriter writer =
        new DefaultMemoryWriter(props, sessionStore, episodicStore, providerOf(llmService));

    String workflowId = "chat-demo";

    ExecutionEvent user = ExecutionEvent.of(workflowId, ExecutionEventType.USER_MESSAGE, "hello");
    writer.onEvent(user);

    ExecutionEvent done = ExecutionEvent.of(workflowId, ExecutionEventType.COMPLETED, "completed");
    done.getPayload().put("answer", "world");
    writer.onEvent(done);

    SessionMemory memory = sessionStore.get("demo");
    assertNotNull(memory);
    assertEquals(2, memory.getInitialMessages().size());
    assertEquals(2, memory.getMessages().size());
    assertEquals("user", memory.getInitialMessages().get(0).getRole());
    assertEquals("hello", memory.getInitialMessages().get(0).getText());
    assertEquals("assistant", memory.getInitialMessages().get(1).getRole());
    assertEquals("world", memory.getInitialMessages().get(1).getText());
  }

  @Test
  void doesNotAddToolResultsIntoSessionMessages() {
    MemoryProperties props = new MemoryProperties();
    props.setEnabled(true);

    InMemorySessionStore sessionStore = new InMemorySessionStore();
    InMemoryEpisodicStore episodicStore = new InMemoryEpisodicStore();
    LlmService llmService = Mockito.mock(LlmService.class);
    Mockito.when(llmService.isEnabled()).thenReturn(false);
    DefaultMemoryWriter writer =
        new DefaultMemoryWriter(props, sessionStore, episodicStore, providerOf(llmService));

    String workflowId = "chat-demo";

    ExecutionEvent tool = ExecutionEvent.of(workflowId, ExecutionEventType.TOOL_RESULT, "web_search");
    tool.getPayload().put("toolName", "web_search");
    tool.getPayload().put("stepId", "s1");
    writer.onEvent(tool);

    SessionMemory memory = sessionStore.get("demo");
    assertEquals(null, memory);
    assertEquals(1, episodicStore.entries.size());
  }

  @Test
  void recordsErrorIntoEpisodicMemory() {
    MemoryProperties props = new MemoryProperties();
    props.setEnabled(true);

    InMemorySessionStore sessionStore = new InMemorySessionStore();
    InMemoryEpisodicStore episodicStore = new InMemoryEpisodicStore();
    LlmService llmService = Mockito.mock(LlmService.class);
    Mockito.when(llmService.isEnabled()).thenReturn(false);
    DefaultMemoryWriter writer =
        new DefaultMemoryWriter(props, sessionStore, episodicStore, providerOf(llmService));

    String workflowId = "chat-demo";
    ExecutionEvent error = ExecutionEvent.of(workflowId, ExecutionEventType.ERROR, "boom");
    writer.onEvent(error);

    assertEquals(1, episodicStore.entries.size());
    assertEquals("ERROR", episodicStore.entries.get(0).getEventType());
  }

  private static class InMemorySessionStore implements SessionMemoryStore {
    private final ConcurrentHashMap<String, SessionMemory> map = new ConcurrentHashMap<String, SessionMemory>();

    @Override
    public SessionMemory get(String sessionId) {
      return map.get(sessionId);
    }

    @Override
    public void upsert(SessionMemory memory) {
      map.put(memory.getSessionId(), memory);
    }
  }

  private static class InMemoryEpisodicStore implements EpisodicMemoryStore {
    private final List<EpisodicMemoryEntry> entries = new ArrayList<EpisodicMemoryEntry>();

    @Override
    public void append(EpisodicMemoryEntry entry) {
      entries.add(entry);
    }

    @Override
    public List<EpisodicMemoryEntry> search(String sessionId, String query, int limit) {
      return entries;
    }
  }

  private static ObjectProvider<LlmService> providerOf(final LlmService llm) {
    return new ObjectProvider<LlmService>() {
      @Override
      public LlmService getObject(Object... args) {
        return llm;
      }

      @Override
      public LlmService getIfAvailable() {
        return llm;
      }

      @Override
      public LlmService getIfUnique() {
        return llm;
      }

      @Override
      public LlmService getObject() {
        return llm;
      }
    };
  }
}
