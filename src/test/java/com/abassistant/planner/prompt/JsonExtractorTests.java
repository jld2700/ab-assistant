package com.abassistant.planner.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class JsonExtractorTests {
  @Test
  void extractsFirstJsonObjectFromMixedText() {
    String text =
        "some text\n"
            + "```json\n"
            + "{\"a\":1,\"b\":{\"c\":2}}\n"
            + "```\n"
            + "more text {\"ignored\":true}";
    assertEquals("{\"a\":1,\"b\":{\"c\":2}}", JsonExtractor.extractFirstJsonObject(text));
  }

  @Test
  void handlesBracesInsideString() {
    String text = "prefix {\"a\":\"} not end\",\"b\":2} suffix";
    assertEquals("{\"a\":\"} not end\",\"b\":2}", JsonExtractor.extractFirstJsonObject(text));
  }

  @Test
  void returnsNullWhenNoObject() {
    assertNull(JsonExtractor.extractFirstJsonObject("no json here"));
  }
}

