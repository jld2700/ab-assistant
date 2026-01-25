package com.abassistant.planner;

import com.abassistant.agent.SubAgentRegistry;
import com.abassistant.critic.CriticService;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.MemoryService;
import com.abassistant.planner.impl.LlmPlanner;
import com.abassistant.tool.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class PlannerService {
  private final ToolRegistry toolRegistry;
  private final LlmService llmService;
  private final MemoryService memoryService;
  private final LlmPlanner llmPlanner;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public PlannerService(
      ToolRegistry toolRegistry,
      LlmService llmService,
      MemoryService memoryService,
      SubAgentRegistry subAgentRegistry,
      CriticService criticService) {
    this.toolRegistry = toolRegistry;
    this.llmService = llmService;
    this.memoryService = memoryService;
    this.llmPlanner = new LlmPlanner(toolRegistry, llmService, subAgentRegistry, criticService);
  }

  public Plan plan(String userQuery, Map<String, Object> context) {
    return plan(userQuery, context, null);
  }

  public Plan plan(String userQuery, Map<String, Object> context, String sessionId) {
    if (!llmService.isEnabled()) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "LLM service is disabled or not configured");
    }

    Map<String, Object> enriched = memoryService.enrichContext(sessionId, userQuery, context);
    Plan plan = llmPlanner.plan(userQuery, serializeContext(enriched));
    if (plan == null) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "LLM returned an invalid Plan");
    }
    return plan;
  }

  private String serializeContext(Map<String, Object> context) {
    if (context == null || context.isEmpty()) {
      return "";
    }
    try {
      return objectMapper.writeValueAsString(context);
    } catch (Exception e) {
      return String.valueOf(context);
    }
  }
}
