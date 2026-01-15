package com.abassistant.executor.workflow;

import com.abassistant.executor.ExecutionStatus;
import com.abassistant.planner.Plan;
import java.util.HashMap;
import java.util.Map;

public class ChatExecutionResult {
  private String workflowId;
  private ExecutionStatus status;
  private Plan plan;
  private String answer;
  private String question;
  private Map<String, Object> toolResults = new HashMap<String, Object>();
  private int nextStepIndex;

  public String getWorkflowId() {
    return workflowId;
  }

  public void setWorkflowId(String workflowId) {
    this.workflowId = workflowId;
  }

  public ExecutionStatus getStatus() {
    return status;
  }

  public void setStatus(ExecutionStatus status) {
    this.status = status;
  }

  public Plan getPlan() {
    return plan;
  }

  public void setPlan(Plan plan) {
    this.plan = plan;
  }

  public String getAnswer() {
    return answer;
  }

  public void setAnswer(String answer) {
    this.answer = answer;
  }

  public String getQuestion() {
    return question;
  }

  public void setQuestion(String question) {
    this.question = question;
  }

  public Map<String, Object> getToolResults() {
    return toolResults;
  }

  public void setToolResults(Map<String, Object> toolResults) {
    this.toolResults = toolResults;
  }

  public int getNextStepIndex() {
    return nextStepIndex;
  }

  public void setNextStepIndex(int nextStepIndex) {
    this.nextStepIndex = nextStepIndex;
  }
}
