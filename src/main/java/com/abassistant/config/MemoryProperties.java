package com.abassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "memory")
public class MemoryProperties {
  private boolean enabled = true;
  private String dir = "data/memory";
  private int recentMax = 20;
  private int semanticMax = 8;

  // SessionMemory windowing:
  // - keep first N messages as initialMessages (never drop)
  // - keep recent messages separately (can temporarily buffer larger before LLM compaction)
  private int sessionInitialKeep = 3;
  private int sessionRecentKeep = 10;
  private int sessionRecentBufferMax = 20;

  // Middle Summary compaction (L1): use LLM to periodically compress a growing conversation into a stable summary.
  private boolean middleSummaryLlmEnabled = true;
  private int middleSummaryMinNewMessages = 6;
  private long middleSummaryMinIntervalMs = 60000;
  private int middleSummaryMaxWindowMessages = 12;
  private boolean middleSummaryForceOnCompleted = true;

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getDir() {
    return dir;
  }

  public void setDir(String dir) {
    this.dir = dir;
  }

  public int getRecentMax() {
    return recentMax;
  }

  public void setRecentMax(int recentMax) {
    this.recentMax = recentMax;
  }

  public int getSemanticMax() {
    return semanticMax;
  }

  public void setSemanticMax(int semanticMax) {
    this.semanticMax = semanticMax;
  }

  public int getSessionInitialKeep() {
    return sessionInitialKeep;
  }

  public void setSessionInitialKeep(int sessionInitialKeep) {
    this.sessionInitialKeep = sessionInitialKeep;
  }

  public int getSessionRecentKeep() {
    return sessionRecentKeep;
  }

  public void setSessionRecentKeep(int sessionRecentKeep) {
    this.sessionRecentKeep = sessionRecentKeep;
  }

  public int getSessionRecentBufferMax() {
    return sessionRecentBufferMax;
  }

  public void setSessionRecentBufferMax(int sessionRecentBufferMax) {
    this.sessionRecentBufferMax = sessionRecentBufferMax;
  }

  public boolean isMiddleSummaryLlmEnabled() {
    return middleSummaryLlmEnabled;
  }

  public void setMiddleSummaryLlmEnabled(boolean middleSummaryLlmEnabled) {
    this.middleSummaryLlmEnabled = middleSummaryLlmEnabled;
  }

  public int getMiddleSummaryMinNewMessages() {
    return middleSummaryMinNewMessages;
  }

  public void setMiddleSummaryMinNewMessages(int middleSummaryMinNewMessages) {
    this.middleSummaryMinNewMessages = middleSummaryMinNewMessages;
  }

  public long getMiddleSummaryMinIntervalMs() {
    return middleSummaryMinIntervalMs;
  }

  public void setMiddleSummaryMinIntervalMs(long middleSummaryMinIntervalMs) {
    this.middleSummaryMinIntervalMs = middleSummaryMinIntervalMs;
  }

  public int getMiddleSummaryMaxWindowMessages() {
    return middleSummaryMaxWindowMessages;
  }

  public void setMiddleSummaryMaxWindowMessages(int middleSummaryMaxWindowMessages) {
    this.middleSummaryMaxWindowMessages = middleSummaryMaxWindowMessages;
  }

  public boolean isMiddleSummaryForceOnCompleted() {
    return middleSummaryForceOnCompleted;
  }

  public void setMiddleSummaryForceOnCompleted(boolean middleSummaryForceOnCompleted) {
    this.middleSummaryForceOnCompleted = middleSummaryForceOnCompleted;
  }
}
