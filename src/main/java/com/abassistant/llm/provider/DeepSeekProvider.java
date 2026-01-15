package com.abassistant.llm.provider;

import com.abassistant.config.LlmProperties;
import com.abassistant.llm.LlmProviderConfig;
import org.springframework.stereotype.Component;

@Component
public class DeepSeekProvider implements LlmProvider {
  @Override
  public String id() {
    return "deepseek";
  }

  @Override
  public LlmProviderConfig resolve(LlmProperties properties) {
    LlmProperties.ProviderProperties p = properties.getDeepseek();
    String baseUrl = firstNonBlank(p.getBaseUrl(), "https://api.deepseek.com");
    String apiKey = p.getApiKey();
    String model = p.getModel();
    return new LlmProviderConfig(id(), baseUrl, apiKey, model);
  }

  private static String firstNonBlank(String value, String defaultValue) {
    return value == null || value.trim().isEmpty() ? defaultValue : value;
  }
}
