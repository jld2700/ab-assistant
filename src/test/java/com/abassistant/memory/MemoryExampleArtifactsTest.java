package com.abassistant.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.abassistant.config.MemoryProperties;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.model.MiddleSummary;
import com.abassistant.memory.model.SessionMemory;
import com.abassistant.memory.store.FileEpisodicMemoryStore;
import com.abassistant.memory.store.FileSessionMemoryStore;
import com.abassistant.memory.store.SessionMemoryStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Generates a real SessionMemory JSON file under {@code target/memory-example/} to inspect the current
 * windowing + compaction behavior.
 */
class MemoryExampleArtifactsTest {
  @Test
  void generatesSessionMemoryExample() throws Exception {
    Path dir = Paths.get("target", "memory-example");
    if (Files.exists(dir)) {
      deleteRecursive(dir);
    }
    Files.createDirectories(dir);

    MemoryProperties props = new MemoryProperties();
    props.setEnabled(true);
    props.setDir(dir.toString());

    // Your desired policy:
    // - initial keep 3
    // - recent keep 10
    // - buffer up to 20 until compaction, then shrink to 10
    props.setSessionInitialKeep(3);
    props.setSessionRecentKeep(10);
    props.setSessionRecentBufferMax(20);

    // Make compaction deterministic for this example:
    // - don't trigger by "new message count"; only trigger by bufferMax (20)
    // - allow compaction without interval waiting
    // - don't force on COMPLETED; rely on window policy
    props.setMiddleSummaryMinNewMessages(999);
    props.setMiddleSummaryMinIntervalMs(0);
    props.setMiddleSummaryForceOnCompleted(false);
    props.setMiddleSummaryMaxWindowMessages(12);

    LlmService llm = Mockito.mock(LlmService.class);
    Mockito.when(llm.isEnabled()).thenReturn(true);
    Mockito.when(llm.chatCompletions(Mockito.anyString(), Mockito.anyString(), Mockito.anyString()))
        .thenReturn(
            "{"
                + "\"bullets\":[\"会话示例：已累计若干轮对话并触发压缩\"],"
                + "\"pendingClarifications\":[],"
                + "\"constraints\":[\"工具不允许副作用\"]"
                + "}");

    SessionMemoryStore sessionStore = new FileSessionMemoryStore(dir.toString());
    FileEpisodicMemoryStore episodicStore = new FileEpisodicMemoryStore(dir.toString());

    DefaultMemoryWriter writer = new DefaultMemoryWriter(props, sessionStore, episodicStore, providerOf(llm));

    String unique = "memdemo-" + UUID.randomUUID().toString().replaceAll("[^a-zA-Z0-9]", "").substring(0, 8);
    String workflowId = "chat-" + unique;

    // Simulate 11 "turns": each turn writes 1 user + 1 assistant message (total 22 messages).
    // With initialKeep=3, recentMessages will be 19 (not yet compacted).
    for (int i = 1; i <= 11; i++) {
      ExecutionEvent user = ExecutionEvent.of(workflowId, ExecutionEventType.USER_MESSAGE, "用户问题 " + i);
      writer.onEvent(user);

      ExecutionEvent done = ExecutionEvent.of(workflowId, ExecutionEventType.COMPLETED, "completed");
      done.getPayload().put("answer", "助手回答 " + i);
      writer.onEvent(done);
    }

    SessionMemory before = sessionStore.get(unique);
    assertNotNull(before);
    assertEquals(3, before.getInitialMessages().size());
    assertEquals(22, before.getMessages().size());
    assertEquals(19, before.getRecentMessages().size());

    // Add one more user message to hit recentBufferMax(20) and trigger LLM compaction immediately.
    ExecutionEvent trigger = ExecutionEvent.of(workflowId, ExecutionEventType.USER_MESSAGE, "用户问题 12");
    writer.onEvent(trigger);

    SessionMemory memory = sessionStore.get(unique);
    assertNotNull(memory);
    assertEquals(3, memory.getInitialMessages().size());
    assertEquals(10, memory.getRecentMessages().size());
    assertEquals(23, memory.getMessages().size());

    MiddleSummary summary = memory.getMiddleSummary();
    assertNotNull(summary);
    assertTrue(summary.getBullets() != null && !summary.getBullets().isEmpty());

    // Artifacts:
    // - target/memory-example/sessions/<sessionId>.json
    // - target/memory-example/episodic/<sessionId>.jsonl
  }

  private static void deleteRecursive(Path path) throws Exception {
    if (path == null || !Files.exists(path)) {
      return;
    }
    if (Files.isDirectory(path)) {
      try (java.util.stream.Stream<Path> stream = Files.list(path)) {
        for (Path child : (Iterable<Path>) stream::iterator) {
          deleteRecursive(child);
        }
      }
    }
    Files.deleteIfExists(path);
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
