package com.abassistant.planner;

import com.abassistant.planner.model.StepType;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

public class PlanStep {
  private String stepId;
  private String title;
  private StepType type;
  private String toolName;
  private JsonNode toolArgs;
  private List<String> dependsOn = new ArrayList<String>();
  private String successCriteria;
  private String fallback;

  // SubAgent related fields
  private String subAgentName;
  private String subAgentTask;
  private String expectedOutput;

  public String getStepId() {
    return stepId;
  }

  public void setStepId(String stepId) {
    this.stepId = stepId;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public StepType getType() {
    return type;
  }

  public void setType(StepType type) {
    this.type = type;
  }

  public String getToolName() {
    return toolName;
  }

  public void setToolName(String toolName) {
    this.toolName = toolName;
  }

  public JsonNode getToolArgs() {
    return toolArgs;
  }

  public void setToolArgs(JsonNode toolArgs) {
    this.toolArgs = toolArgs;
  }

  public List<String> getDependsOn() {
    return dependsOn;
  }

  public void setDependsOn(List<String> dependsOn) {
    this.dependsOn = dependsOn;
  }

  public String getSuccessCriteria() {
    return successCriteria;
  }

  public void setSuccessCriteria(String successCriteria) {
    this.successCriteria = successCriteria;
  }

  public String getFallback() {
    return fallback;
  }

  public void setFallback(String fallback) {
    this.fallback = fallback;
  }

  // SubAgent related getters and setters

  public String getSubAgentName() {
    return subAgentName;
  }

  public void setSubAgentName(String subAgentName) {
    this.subAgentName = subAgentName;
  }

  public String getSubAgentTask() {
    return subAgentTask;
  }

  public void setSubAgentTask(String subAgentTask) {
    this.subAgentTask = subAgentTask;
  }

  public String getExpectedOutput() {
    return expectedOutput;
  }

  public void setExpectedOutput(String expectedOutput) {
    this.expectedOutput = expectedOutput;
  }
}

