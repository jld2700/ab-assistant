package com.abassistant.planner.impl;

import com.abassistant.llm.LlmService;
import com.abassistant.planner.Plan;
import com.abassistant.planner.prompt.JsonExtractor;
import com.abassistant.planner.prompt.PlannerPromptTemplate;
import com.abassistant.tool.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;

public class LlmPlanner {
  private final ToolRegistry toolRegistry;
  private final LlmService llmService;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public LlmPlanner(ToolRegistry toolRegistry, LlmService llmService) {
    this.toolRegistry = toolRegistry;
    this.llmService = llmService;
  }

  public Plan plan(String userQuery, String context) {
    String systemPrompt =
        PlannerPromptTemplate.build(
            userQuery,
            context,
            "",
            toolRegistry.formatAvailableTools(),
            toolRegistry.formatToolSchemasJson());

    String raw = llmService.chatCompletions(systemPrompt, "Return the JSON Plan.", "planner.plan");
    if (raw == null || raw.trim().isEmpty()) {
      return null;
    }

    String json = JsonExtractor.extractFirstJsonObject(raw);
    if (json == null) {
      return null;
    }

    try {
      Plan plan = objectMapper.readValue(json, Plan.class);
      if (plan.getSteps() == null) {
        plan.setSteps(Collections.emptyList());
      }
      if (plan.getAssumptions() == null) {
        plan.setAssumptions(Collections.emptyList());
      }
      return plan;
    } catch (Exception e) {
      return null;
    }
  }
}
