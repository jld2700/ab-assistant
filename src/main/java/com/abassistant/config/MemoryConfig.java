package com.abassistant.config;

import com.abassistant.memory.store.EpisodicMemoryStore;
import com.abassistant.memory.store.FileEpisodicMemoryStore;
import com.abassistant.memory.store.FileSessionMemoryStore;
import com.abassistant.memory.store.SessionMemoryStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MemoryConfig {
  @Bean
  public SessionMemoryStore sessionMemoryStore(MemoryProperties props) {
    return new FileSessionMemoryStore(props == null ? "data/memory" : props.getDir());
  }

  @Bean
  public EpisodicMemoryStore episodicMemoryStore(MemoryProperties props) {
    return new FileEpisodicMemoryStore(props == null ? "data/memory" : props.getDir());
  }
}
