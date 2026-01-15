package com.abassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "llm")
public class LlmProperties {
  private boolean enabled = false;
  private String provider = "openai";

  private ProviderProperties openai = new ProviderProperties();
  private ProviderProperties deepseek = new ProviderProperties();
  private ProviderProperties siliconflow = new ProviderProperties();

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getProvider() {
    return provider;
  }

  public void setProvider(String provider) {
    this.provider = provider;
  }

  public ProviderProperties getOpenai() {
    return openai;
  }

  public void setOpenai(ProviderProperties openai) {
    this.openai = openai;
  }

  public ProviderProperties getDeepseek() {
    return deepseek;
  }

  public void setDeepseek(ProviderProperties deepseek) {
    this.deepseek = deepseek;
  }

  public ProviderProperties getSiliconflow() {
    return siliconflow;
  }

  public void setSiliconflow(ProviderProperties siliconflow) {
    this.siliconflow = siliconflow;
  }

  public static class ProviderProperties {
    private String baseUrl;
    private String apiKey;
    private String model;

    public String getBaseUrl() {
      return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
      this.baseUrl = baseUrl;
    }

    public String getApiKey() {
      return apiKey;
    }

    public void setApiKey(String apiKey) {
      this.apiKey = apiKey;
    }

    public String getModel() {
      return model;
    }

    public void setModel(String model) {
      this.model = model;
    }
  }
}
