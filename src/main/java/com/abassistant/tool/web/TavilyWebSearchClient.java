package com.abassistant.tool.web;

import com.abassistant.config.TavilyWebSearchProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class TavilyWebSearchClient {
  private final TavilyWebSearchProperties properties;
  private final RestTemplate restTemplate = new RestTemplate();
  private final ObjectMapper objectMapper = new ObjectMapper();

  public TavilyWebSearchClient(TavilyWebSearchProperties properties) {
    this.properties = properties;
  }

  public TavilyWebSearchResponse search(String query, Integer topK) {
    if (!properties.isEnabled()) {
      throw new IllegalStateException("web_search is disabled");
    }
    if (!properties.isConfigured()) {
      throw new IllegalStateException("web_search (tavily) apiKey is not configured");
    }
    if (query == null || query.trim().isEmpty()) {
      throw new IllegalArgumentException("web_search query is required");
    }

    int maxResults = topK == null ? properties.getDefaultTopK() : topK.intValue();
    if (maxResults <= 0) {
      maxResults = properties.getDefaultTopK();
    }
    if (maxResults > 10) {
      maxResults = 10;
    }

    String baseUrl = properties.getBaseUrl() == null ? "" : properties.getBaseUrl().trim();
    if (baseUrl.endsWith("/")) {
      baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
    }
    String url = baseUrl + "/search";

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("api_key", properties.getApiKey());
    payload.put("query", query.trim());
    payload.put("max_results", maxResults);
    payload.put("search_depth", properties.getSearchDepth() == null ? "basic" : properties.getSearchDepth().trim());
    payload.put("include_answer", false);
    payload.put("include_raw_content", true);
    payload.put("include_images", false);

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);

    HttpEntity<String> entity;
    try {
      entity = new HttpEntity<String>(objectMapper.writeValueAsString(payload), headers);
    } catch (Exception e) {
      throw new IllegalStateException("failed to encode request payload");
    }

    ResponseEntity<String> response;
    try {
      response = restTemplate.postForEntity(url, entity, String.class);
    } catch (Exception e) {
      throw new IllegalStateException("tavily request failed: " + e.getMessage());
    }

    if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
      throw new IllegalStateException("tavily request failed with status " + response.getStatusCodeValue());
    }

    String raw = response.getBody();
    List<Map<String, Object>> results = parseResults(raw);
    return new TavilyWebSearchResponse(query.trim(), maxResults, results, raw);
  }

  private List<Map<String, Object>> parseResults(String rawJson) {
    List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
    if (rawJson == null || rawJson.trim().isEmpty()) {
      return out;
    }

    try {
      JsonNode root = objectMapper.readTree(rawJson);
      JsonNode results = root.path("results");
      if (!results.isArray()) {
        return out;
      }
      ArrayNode array = (ArrayNode) results;
      for (int i = 0; i < array.size(); i++) {
        JsonNode item = array.get(i);
        if (item == null || !item.isObject()) {
          continue;
        }
        Map<String, Object> hit = new HashMap<String, Object>();
        hit.put("title", item.path("title").asText(""));
        hit.put("url", item.path("url").asText(""));
        hit.put("snippet", item.path("content").asText(""));
        if (!item.path("score").isMissingNode() && !item.path("score").isNull()) {
          hit.put("score", item.path("score").asDouble());
        }
        out.add(hit);
      }
    } catch (Exception ignored) {
      return out;
    }

    return out;
  }

  public static class TavilyWebSearchResponse {
    private final String query;
    private final int topK;
    private final List<Map<String, Object>> results;
    private final String raw;

    public TavilyWebSearchResponse(
        String query, int topK, List<Map<String, Object>> results, String raw) {
      this.query = query;
      this.topK = topK;
      this.results = results;
      this.raw = raw;
    }

    public String getQuery() {
      return query;
    }

    public int getTopK() {
      return topK;
    }

    public List<Map<String, Object>> getResults() {
      return results;
    }

    public String getRaw() {
      return raw;
    }
  }
}
