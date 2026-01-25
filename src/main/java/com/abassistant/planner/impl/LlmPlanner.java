package com.abassistant.planner.impl;

import com.abassistant.agent.SubAgentRegistry;
import com.abassistant.agent.SubAgentSpec;
import com.abassistant.critic.CriticService;
import com.abassistant.executor.Confidence;
import com.abassistant.llm.LlmService;
import com.abassistant.planner.Plan;
import com.abassistant.planner.prompt.JsonExtractor;
import com.abassistant.planner.prompt.PlannerPromptTemplate;
import com.abassistant.tool.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LlmPlanner {
  private static final Logger log = LoggerFactory.getLogger(LlmPlanner.class);

  private final ToolRegistry toolRegistry;
  private final LlmService llmService;
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final SubAgentRegistry subAgentRegistry;
  private final CriticService criticService;

  // Critique 配置
  private boolean critiqueEnabled = true;
  private double critiqueThreshold = 0.6; // 置信度低于此值时触发 Critique

  public LlmPlanner(ToolRegistry toolRegistry, LlmService llmService, SubAgentRegistry subAgentRegistry, CriticService criticService) {
    this.toolRegistry = toolRegistry;
    this.llmService = llmService;
    this.subAgentRegistry = subAgentRegistry;
    this.criticService = criticService;
  }

  public Plan plan(String userQuery, String context) {
    // Get available SubAgents
    List<SubAgentSpec> subAgents = subAgentRegistry != null
        ? new ArrayList<>(subAgentRegistry.getAllSpecs())
        : Collections.emptyList();

    String systemPrompt =
        PlannerPromptTemplate.build(
            userQuery,
            context,
            "",
            toolRegistry.formatAvailableTools(),
            toolRegistry.formatToolSchemasJson(),
            subAgents);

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

      // 应用 Critique 审查（如果启用）
      if (critiqueEnabled) {
        plan = applyCritique(userQuery, plan, json);
      }

      return plan;
    } catch (Exception e) {
      log.warn("Failed to parse plan: {}", e.getMessage());
      return null;
    }
  }

  /**
   * 应用 Critique 审查改进 Plan
   */
  private Plan applyCritique(String userQuery, Plan originalPlan, String planJson) {
    try {
      log.info("Applying critique to plan for query: {}", userQuery);

      Confidence evaluation = criticService.evaluatePlan(userQuery, planJson);

      log.info("Evaluation result: isDeep={}, hasSignificantImprovement={}, score={}",
          evaluation.isDeepEvaluation(), evaluation.hasSignificantImprovement(), evaluation.getScore());

      // 如果是深度评估且有显著改进，使用改进后的 Plan
      if (evaluation.isDeepEvaluation() && evaluation.hasSignificantImprovement()) {
        String improvedJson = evaluation.getImprovedContent();
        if (improvedJson != null && !improvedJson.equals(planJson)) {
          Plan improvedPlan = objectMapper.readValue(improvedJson, Plan.class);
          if (improvedPlan.getSteps() == null) {
            improvedPlan.setSteps(Collections.emptyList());
          }
          if (improvedPlan.getAssumptions() == null) {
            improvedPlan.setAssumptions(Collections.emptyList());
          }

          log.info("Using improved plan from evaluation (improvementScore: {})",
              evaluation.getImprovementScore());
          return improvedPlan;
        }
      }

      // 否则返回原始 Plan
      return originalPlan;

    } catch (Exception e) {
      log.warn("Critique failed, using original plan: {}", e.getMessage());
      return originalPlan;
    }
  }

  /**
   * 启用或禁用 Critique 审查
   */
  public void setCritiqueEnabled(boolean enabled) {
    this.critiqueEnabled = enabled;
  }

  /**
   * 设置 Critique 触发阈值
   */
  public void setCritiqueThreshold(double threshold) {
    this.critiqueThreshold = threshold;
  }
}
