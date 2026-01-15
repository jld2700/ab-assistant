package com.abassistant.memory.model;

import java.util.ArrayList;
import java.util.List;

public class MemoryContext {
  private List<String> constraints = new ArrayList<String>();
  private List<KeyValue> profileFacts = new ArrayList<KeyValue>();
  private MiddleSummary middleSummary;
  private List<RecentItem> recent = new ArrayList<RecentItem>();
  private List<SemanticBullet> semantic = new ArrayList<SemanticBullet>();

  public List<String> getConstraints() {
    return constraints;
  }

  public void setConstraints(List<String> constraints) {
    this.constraints = constraints == null ? new ArrayList<String>() : constraints;
  }

  public List<KeyValue> getProfileFacts() {
    return profileFacts;
  }

  public void setProfileFacts(List<KeyValue> profileFacts) {
    this.profileFacts = profileFacts == null ? new ArrayList<KeyValue>() : profileFacts;
  }

  public MiddleSummary getMiddleSummary() {
    return middleSummary;
  }

  public void setMiddleSummary(MiddleSummary middleSummary) {
    this.middleSummary = middleSummary;
  }

  public List<RecentItem> getRecent() {
    return recent;
  }

  public void setRecent(List<RecentItem> recent) {
    this.recent = recent == null ? new ArrayList<RecentItem>() : recent;
  }

  public List<SemanticBullet> getSemantic() {
    return semantic;
  }

  public void setSemantic(List<SemanticBullet> semantic) {
    this.semantic = semantic == null ? new ArrayList<SemanticBullet>() : semantic;
  }
}

