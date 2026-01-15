package com.abassistant.llm.provider;

import com.abassistant.config.LlmProperties;
import com.abassistant.llm.LlmProviderConfig;
import org.springframework.stereotype.Component;

@Component
public class OpenAiProvider implements LlmProvider {
  @Override
  public String id() {
    return "openai";
  }

  @Override
  public LlmProviderConfig resolve(LlmProperties properties) {
    LlmProperties.ProviderProperties p = properties.getOpenai();
    String baseUrl = firstNonBlank(p.getBaseUrl(), "https://api.openai.com");
    String apiKey = p.getApiKey();
    String model = firstNonBlank(p.getModel(), "gpt-4o-mini");
    return new LlmProviderConfig(id(), baseUrl, apiKey, model);
  }

  private static String firstNonBlank(String value, String defaultValue) {
    return value == null || value.trim().isEmpty() ? defaultValue : value;
  }
}
