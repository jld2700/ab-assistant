package com.abassistant.llm.provider;

import com.abassistant.config.LlmProperties;
import com.abassistant.llm.LlmProviderConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ProviderSelector {
  private final Map<String, LlmProvider> providersById;

  public ProviderSelector(List<LlmProvider> providers) {
    Map<String, LlmProvider> map = new HashMap<String, LlmProvider>();
    if (providers != null) {
      for (LlmProvider provider : providers) {
        if (provider != null && provider.id() != null) {
          map.put(provider.id().toLowerCase(Locale.ROOT), provider);
        }
      }
    }
    this.providersById = map;
  }

  public LlmProviderConfig select(LlmProperties properties) {
    String requested = properties.getProvider();
    if (requested == null) {
      requested = "openai";
    }
    LlmProvider provider = providersById.get(requested.toLowerCase(Locale.ROOT));
    if (provider == null) {
      provider = providersById.get("openai");
    }
    if (provider == null) {
      return null;
    }
    return provider.resolve(properties);
  }
}
