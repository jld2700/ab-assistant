package com.abassistant.llm;

public class LlmProviderConfig {
  private final String providerId;
  private final String baseUrl;
  private final String apiKey;
  private final String model;

  public LlmProviderConfig(String providerId, String baseUrl, String apiKey, String model) {
    this.providerId = providerId;
    this.baseUrl = baseUrl;
    this.apiKey = apiKey;
    this.model = model;
  }

  public String getProviderId() {
    return providerId;
  }

  public String getBaseUrl() {
    return baseUrl;
  }

  public String getApiKey() {
    return apiKey;
  }

  public String getModel() {
    return model;
  }

  public boolean isComplete() {
    return notBlank(baseUrl) && notBlank(apiKey) && notBlank(model);
  }

  private static boolean notBlank(String s) {
    return s != null && !s.trim().isEmpty();
  }
}

