package com.abassistant.llm.provider;

import com.abassistant.config.LlmProperties;
import com.abassistant.llm.LlmProviderConfig;
import org.springframework.stereotype.Component;

@Component
public class SiliconFlowProvider implements LlmProvider {
  @Override
  public String id() {
    return "siliconflow";
  }

  @Override
  public LlmProviderConfig resolve(LlmProperties properties) {
    LlmProperties.ProviderProperties p = properties.getSiliconflow();
    String baseUrl = firstNonBlank(p.getBaseUrl(), "https://api.siliconflow.cn");
    String apiKey = p.getApiKey();
    String model = p.getModel();
    return new LlmProviderConfig(id(), baseUrl, apiKey, model);
  }

  private static String firstNonBlank(String value, String defaultValue) {
    return value == null || value.trim().isEmpty() ? defaultValue : value;
  }
}
