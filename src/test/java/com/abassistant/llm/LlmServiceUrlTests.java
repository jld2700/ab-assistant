package com.abassistant.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LlmServiceUrlTests {
  @Test
  void resolvesChatCompletionsUrl() {
    assertEquals(
        "https://example.com/v1/chat/completions", LlmService.resolveChatCompletionsUrl("https://example.com"));
    assertEquals(
        "https://example.com/v1/chat/completions", LlmService.resolveChatCompletionsUrl("https://example.com/"));
    assertEquals(
        "https://example.com/v1/chat/completions", LlmService.resolveChatCompletionsUrl("https://example.com/v1"));
    assertEquals(
        "https://example.com/v1/chat/completions", LlmService.resolveChatCompletionsUrl("https://example.com/v1/"));
    assertEquals(
        "https://example.com/v1/chat/completions",
        LlmService.resolveChatCompletionsUrl("https://example.com/v1/chat/completions"));
  }
}

