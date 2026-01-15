package com.abassistant.planner;

import com.abassistant.planner.model.CognitiveStrategy;
import com.abassistant.planner.model.ExecutionStrategy;
import java.util.ArrayList;
import java.util.List;

public class Plan {
  private String id;
  private String goal;
  private Double complexityScore;
  private Double confidence;
  private CognitiveStrategy cognitiveStrategy;
  private ExecutionStrategy executionStrategy;
  private List<String> assumptions = new ArrayList<String>();
  private List<PlanStep> steps = new ArrayList<PlanStep>();
  private String stopCondition;

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getGoal() {
    return goal;
  }

  public void setGoal(String goal) {
    this.goal = goal;
  }

  public Double getComplexityScore() {
    return complexityScore;
  }

  public void setComplexityScore(Double complexityScore) {
    this.complexityScore = complexityScore;
  }

  public Double getConfidence() {
    return confidence;
  }

  public void setConfidence(Double confidence) {
    this.confidence = confidence;
  }

  public CognitiveStrategy getCognitiveStrategy() {
    return cognitiveStrategy;
  }

  public void setCognitiveStrategy(CognitiveStrategy cognitiveStrategy) {
    this.cognitiveStrategy = cognitiveStrategy;
  }

  public ExecutionStrategy getExecutionStrategy() {
    return executionStrategy;
  }

  public void setExecutionStrategy(ExecutionStrategy executionStrategy) {
    this.executionStrategy = executionStrategy;
  }

  public List<String> getAssumptions() {
    return assumptions;
  }

  public void setAssumptions(List<String> assumptions) {
    this.assumptions = assumptions;
  }

  public List<PlanStep> getSteps() {
    return steps;
  }

  public void setSteps(List<PlanStep> steps) {
    this.steps = steps;
  }

  public String getStopCondition() {
    return stopCondition;
  }

  public void setStopCondition(String stopCondition) {
    this.stopCondition = stopCondition;
  }
}

