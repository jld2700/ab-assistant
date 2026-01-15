package com.abassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "temporal")
public class TemporalProperties {
  private boolean enabled = false;
  private String target = "127.0.0.1:7233";
  private String namespace = "default";
  private String taskQueue = "abassistant";
  private long sseTimeoutMs = 600000L;

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getTarget() {
    return target;
  }

  public void setTarget(String target) {
    this.target = target;
  }

  public String getNamespace() {
    return namespace;
  }

  public void setNamespace(String namespace) {
    this.namespace = namespace;
  }

  public String getTaskQueue() {
    return taskQueue;
  }

  public void setTaskQueue(String taskQueue) {
    this.taskQueue = taskQueue;
  }

  public long getSseTimeoutMs() {
    return sseTimeoutMs;
  }

  public void setSseTimeoutMs(long sseTimeoutMs) {
    this.sseTimeoutMs = sseTimeoutMs;
  }
}
