package com.abassistant.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.annotation.PreDestroy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SseExecutorConfig {
  private ExecutorService executor;

  @Bean
  public ExecutorService sseExecutorService() {
    this.executor = Executors.newCachedThreadPool();
    return this.executor;
  }

  @PreDestroy
  public void shutdown() {
    if (executor != null) {
      executor.shutdownNow();
    }
  }
}
