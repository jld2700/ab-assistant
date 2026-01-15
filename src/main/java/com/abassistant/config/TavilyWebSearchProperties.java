package com.abassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "web-search.tavily")
public class TavilyWebSearchProperties {
  private boolean enabled = true;
  private String apiKey;
  private String baseUrl = "https://api.tavily.com";
  private String searchDepth = "basic";
  private int defaultTopK = 5;

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getApiKey() {
    return apiKey;
  }

  public void setApiKey(String apiKey) {
    this.apiKey = apiKey;
  }

  public String getBaseUrl() {
    return baseUrl;
  }

  public void setBaseUrl(String baseUrl) {
    this.baseUrl = baseUrl;
  }

  public String getSearchDepth() {
    return searchDepth;
  }

  public void setSearchDepth(String searchDepth) {
    this.searchDepth = searchDepth;
  }

  public int getDefaultTopK() {
    return defaultTopK;
  }

  public void setDefaultTopK(int defaultTopK) {
    this.defaultTopK = defaultTopK;
  }

  public boolean isConfigured() {
    return enabled && apiKey != null && !apiKey.trim().isEmpty();
  }
}
