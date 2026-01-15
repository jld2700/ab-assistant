package com.abassistant.llm.provider;

import com.abassistant.config.LlmProperties;
import com.abassistant.llm.LlmProviderConfig;

public interface LlmProvider {
  String id();

  LlmProviderConfig resolve(LlmProperties properties);
}
