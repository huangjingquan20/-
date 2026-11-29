package com.xinqing.ai.mood.model;

import java.time.LocalDateTime;

public class MoodLog {

  private Long id;
  private Long userId;
  private String moodCode;
  private String moodLabel;
  private Integer intensity;
  private String tags;
  private String note;
  private LocalDateTime createdAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public String getMoodCode() {
    return moodCode;
  }

  public void setMoodCode(String moodCode) {
    this.moodCode = moodCode;
  }

  public String getMoodLabel() {
    return moodLabel;
  }

  public void setMoodLabel(String moodLabel) {
    this.moodLabel = moodLabel;
  }

  public Integer getIntensity() {
    return intensity;
  }

  public void setIntensity(Integer intensity) {
    this.intensity = intensity;
  }

  public String getTags() {
    return tags;
  }

  public void setTags(String tags) {
    this.tags = tags;
  }

  public String getNote() {
    return note;
  }

  public void setNote(String note) {
    this.note = note;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
