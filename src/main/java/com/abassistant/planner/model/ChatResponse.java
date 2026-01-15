package com.abassistant.planner.model;

import com.abassistant.planner.Plan;

public class ChatResponse {
  private String sessionId;
  private Plan plan;

  public String getSessionId() {
    return sessionId;
  }

  public void setSessionId(String sessionId) {
    this.sessionId = sessionId;
  }

  public Plan getPlan() {
    return plan;
  }

  public void setPlan(Plan plan) {
    this.plan = plan;
  }
}

