package com.abassistant.memory.model;

import java.util.ArrayList;
import java.util.List;

public class MiddleSummary {
  private List<String> bullets = new ArrayList<String>();
  private List<String> pendingClarifications = new ArrayList<String>();
  private List<String> constraints = new ArrayList<String>();

  public List<String> getBullets() {
    return bullets;
  }

  public void setBullets(List<String> bullets) {
    this.bullets = bullets == null ? new ArrayList<String>() : bullets;
  }

  public List<String> getPendingClarifications() {
    return pendingClarifications;
  }

  public void setPendingClarifications(List<String> pendingClarifications) {
    this.pendingClarifications =
        pendingClarifications == null ? new ArrayList<String>() : pendingClarifications;
  }

  public List<String> getConstraints() {
    return constraints;
  }

  public void setConstraints(List<String> constraints) {
    this.constraints = constraints == null ? new ArrayList<String>() : constraints;
  }
}

