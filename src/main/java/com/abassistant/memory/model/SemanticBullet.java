package com.abassistant.memory.model;

public class SemanticBullet {
  private String text;
  private double score;
  private EvidenceRef evidenceRef;

  public String getText() {
    return text;
  }

  public void setText(String text) {
    this.text = text;
  }

  public double getScore() {
    return score;
  }

  public void setScore(double score) {
    this.score = score;
  }

  public EvidenceRef getEvidenceRef() {
    return evidenceRef;
  }

  public void setEvidenceRef(EvidenceRef evidenceRef) {
    this.evidenceRef = evidenceRef;
  }
}

