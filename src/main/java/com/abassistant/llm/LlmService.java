package com.abassistant.llm;

import com.abassistant.config.LlmProperties;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventPublisher;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.llm.provider.ProviderSelector;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Collections;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class LlmService {
  private static final Logger log = LoggerFactory.getLogger(LlmService.class);

  private final LlmProperties properties;
  private final ProviderSelector providerSelector;
  private final ExecutionEventPublisher eventPublisher;
  private final RestTemplate restTemplate = new RestTemplate();
  private final ObjectMapper objectMapper = new ObjectMapper();

  public LlmService(
      LlmProperties properties, ProviderSelector providerSelector, ExecutionEventPublisher eventPublisher) {
    this.properties = properties;
    this.providerSelector = providerSelector;
    this.eventPublisher = eventPublisher;
  }

  public boolean isEnabled() {
    if (!properties.isEnabled()) {
      return false;
    }
    LlmProviderConfig config = providerSelector.select(properties);
    return config != null && config.isComplete();
  }

  public String chatCompletions(String systemPrompt, String userPrompt) {
    return chatCompletions(systemPrompt, userPrompt, null, null, null);
  }

  public String chatCompletions(String systemPrompt, String userPrompt, String tag) {
    return chatCompletions(systemPrompt, userPrompt, tag, null, null);
  }

  public String chatCompletions(String systemPrompt, String userPrompt, String tag, String workflowId, String sessionId) {
    if (!isEnabled()) {
      return null;
    }

    LlmProviderConfig config = providerSelector.select(properties);
    if (config == null || !config.isComplete()) {
      return null;
    }

    String url = resolveChatCompletionsUrl(config.getBaseUrl());

    log.debug("LlmService.chatCompletions: tag={}, workflowId={}, sessionId={}, eventPublisher={}",
        tag, workflowId, sessionId, eventPublisher != null ? "not null" : "null");
    if (workflowId != null && eventPublisher != null) {
      ExecutionEvent e = ExecutionEvent.of(workflowId, ExecutionEventType.LLM_CALL, "llm call");
      if (sessionId != null) {
        e.getPayload().put("sessionId", sessionId);
      }
      if (tag != null && !tag.trim().isEmpty()) {
        e.getPayload().put("tag", tag.trim());
      }
      e.getPayload().put("providerId", config.getProviderId());
      e.getPayload().put("model", config.getModel());
      e.getPayload().put("url", url);
      e.getPayload().put("systemPrompt", systemPrompt);
      e.getPayload().put("userPrompt", userPrompt);
      eventPublisher.emit(e);
    }

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("model", config.getModel());
    payload.put("temperature", 0.2);

    ArrayNode messages = objectMapper.createArrayNode();
    ObjectNode system = objectMapper.createObjectNode();
    system.put("role", "system");
    system.put("content", systemPrompt);
    messages.add(system);

    ObjectNode user = objectMapper.createObjectNode();
    user.put("role", "user");
    user.put("content", userPrompt);
    messages.add(user);

    payload.set("messages", messages);

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
    headers.setBearerAuth(config.getApiKey());

    HttpEntity<String> entity;
    try {
      entity = new HttpEntity<String>(objectMapper.writeValueAsString(payload), headers);
    } catch (Exception e) {
      publishError(workflowId, sessionId, config, url, tag, e);
      return null;
    }

    try {
      ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
      if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
        publishError(
            workflowId,
            sessionId,
            config,
            url,
            tag,
            new IllegalStateException(
                "HTTP " + response.getStatusCodeValue() + " " + response.getStatusCode().getReasonPhrase()));
        return null;
      }

      JsonNode root = objectMapper.readTree(response.getBody());
      JsonNode choices = root.path("choices");
      if (!choices.isArray() || choices.size() == 0) {
        publishError(workflowId, sessionId, config, url, tag, new IllegalStateException("missing choices"));
        return null;
      }

      JsonNode content = choices.get(0).path("message").path("content");
      if (content.isMissingNode() || content.isNull()) {
        publishError(workflowId, sessionId, config, url, tag, new IllegalStateException("missing content"));
        return null;
      }
      String out = content.asText();
      if (workflowId != null && eventPublisher != null) {
        ExecutionEvent e = ExecutionEvent.of(workflowId, ExecutionEventType.LLM_RESULT, "llm result");
        if (sessionId != null) {
          e.getPayload().put("sessionId", sessionId);
        }
        if (tag != null && !tag.trim().isEmpty()) {
          e.getPayload().put("tag", tag.trim());
        }
        e.getPayload().put("providerId", config.getProviderId());
        e.getPayload().put("model", config.getModel());
        e.getPayload().put("content", out);
        eventPublisher.emit(e);
      }
      return out;
    } catch (Exception e) {
      publishError(workflowId, sessionId, config, url, tag, e);
      return null;
    }
  }

  private void publishError(
      String workflowId, String sessionId, LlmProviderConfig config, String url, String tag, Exception e) {
    if (workflowId == null || eventPublisher == null) {
      return;
    }
    ExecutionEvent evt = ExecutionEvent.of(workflowId, ExecutionEventType.LLM_ERROR, "llm error");
    if (sessionId != null) {
      evt.getPayload().put("sessionId", sessionId);
    }
    if (tag != null && !tag.trim().isEmpty()) {
      evt.getPayload().put("tag", tag.trim());
    }
    if (config != null) {
      evt.getPayload().put("providerId", config.getProviderId());
      evt.getPayload().put("model", config.getModel());
    }
    evt.getPayload().put("url", url);
    evt.getPayload().put("error", e == null ? "" : String.valueOf(e.getMessage()));
    eventPublisher.emit(evt);
  }

  static String resolveChatCompletionsUrl(String baseUrl) {
    if (baseUrl == null) {
      return null;
    }

    String url = baseUrl.trim();
    if (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }

    if (url.endsWith("/v1/chat/completions")) {
      return url;
    }
    if (url.endsWith("/v1")) {
      return url + "/chat/completions";
    }
    return url + "/v1/chat/completions";
  }
}
