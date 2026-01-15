package com.abassistant.planner.impl;

import com.abassistant.planner.Plan;
import com.abassistant.planner.PlanStep;
import com.abassistant.planner.model.CognitiveStrategy;
import com.abassistant.planner.model.ExecutionStrategy;
import com.abassistant.planner.model.StepType;
import com.abassistant.tool.ToolRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class RuleBasedPlanner {
  private final ToolRegistry toolRegistry;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public RuleBasedPlanner(ToolRegistry toolRegistry) {
    this.toolRegistry = toolRegistry;
  }

  public Plan plan(String userQuery, String context) {
    String query = userQuery == null ? "" : userQuery.trim();
    String queryLower = query.toLowerCase(Locale.ROOT);

    List<String> availableTools = toolRegistry.getAvailableToolNames();
    boolean hasTools = !availableTools.isEmpty();

    boolean needsClarify =
        queryLower.contains("排查")
            || queryLower.contains("诊断")
            || queryLower.contains("为什么")
            || queryLower.contains("怎么查")
            || queryLower.contains("如何查")
            || queryLower.contains("怎么排查")
            || queryLower.contains("如何排查");

    boolean needsEvidence =
        queryLower.contains("查")
            || queryLower.contains("查询")
            || queryLower.contains("搜索")
            || queryLower.contains("文档")
            || queryLower.contains("手册")
            || queryLower.contains("日志")
            || queryLower.contains("指标")
            || queryLower.contains("告警");

    Plan plan = new Plan();
    plan.setId("plan_" + UUID.randomUUID().toString().replace("-", ""));
    plan.setGoal("解决用户问题：" + query);
    plan.setExecutionStrategy(ExecutionStrategy.LINEAR);
    plan.setAssumptions(new ArrayList<String>());

    if (!hasTools || (!needsEvidence && !needsClarify)) {
      plan.setCognitiveStrategy(CognitiveStrategy.DIRECT_ANSWER);
      plan.setComplexityScore(0.2);
      plan.setConfidence(0.8);
      plan.setSteps(Collections.singletonList(generateStep("s1")));
      plan.setStopCondition("已生成最终回答");
      return plan;
    }

    if (needsClarify) {
      plan.setCognitiveStrategy(CognitiveStrategy.MULTI_STEP);
      plan.setComplexityScore(0.7);
      plan.setConfidence(0.45);
      plan.setSteps(multiStepPlan(query, availableTools));
      plan.setStopCondition("用户补齐关键信息且生成最终回答");
      return plan;
    }

    plan.setCognitiveStrategy(CognitiveStrategy.SINGLE_ACTION);
    plan.setComplexityScore(0.6);
    plan.setConfidence(0.6);
    plan.setSteps(singleActionPlan(query, availableTools));
    plan.setStopCondition("已完成一次工具调用且生成最终回答");
    return plan;
  }

  private List<PlanStep> singleActionPlan(String query, List<String> availableTools) {
    List<PlanStep> steps = new ArrayList<PlanStep>();
    steps.add(toolStep("s1", "调用工具获取必要信息", pickToolName(availableTools), defaultToolArgs(query)));
    steps.add(generateStep("s2"));
    steps.get(1).setDependsOn(Collections.singletonList("s1"));
    return steps;
  }

  private List<PlanStep> multiStepPlan(String query, List<String> availableTools) {
    List<PlanStep> steps = new ArrayList<PlanStep>();

    PlanStep ask = new PlanStep();
    ask.setStepId("s1");
    ask.setTitle("请补充关键信息：时间范围/环境/系统名/现象描述（示例：prod，过去 30 分钟，接口名 XXX）");
    ask.setType(StepType.ASK_USER);
    ask.setDependsOn(Collections.<String>emptyList());
    steps.add(ask);

    steps.add(
        toolStep(
            "s2",
            "调用工具收集证据（如检索手册/查询指标/检索日志）",
            pickToolName(availableTools),
            defaultToolArgs(query)));
    steps.get(1).setDependsOn(Collections.singletonList("s1"));

    PlanStep gen = generateStep("s3");
    gen.setDependsOn(Collections.singletonList("s2"));
    steps.add(gen);
    return steps;
  }

  private PlanStep generateStep(String stepId) {
    PlanStep step = new PlanStep();
    step.setStepId(stepId);
    step.setTitle("生成最终回答");
    step.setType(StepType.GENERATE);
    step.setDependsOn(Collections.<String>emptyList());
    return step;
  }

  private PlanStep toolStep(String stepId, String title, String toolName, JsonNode toolArgs) {
    PlanStep step = new PlanStep();
    step.setStepId(stepId);
    step.setTitle(title);
    step.setType(StepType.TOOL);
    step.setToolName(toolName);
    step.setToolArgs(toolArgs);
    step.setDependsOn(Collections.<String>emptyList());
    return step;
  }

  private String pickToolName(List<String> availableTools) {
    if (availableTools.contains("kb_search")) {
      return "kb_search";
    }
    return availableTools.get(0);
  }

  private JsonNode defaultToolArgs(String query) {
    ObjectNode node = objectMapper.createObjectNode();
    node.put("query", query);
    node.put("topK", 5);
    return node;
  }
}
