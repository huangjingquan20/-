package com.xinqing.ai.alert.model;

import java.time.LocalDateTime;

public class CrisisAlert {

  private Long id;
  private Long userId;
  private String username;
  private Long conversationId;
  private String conversationTitle;
  private String riskLevel;
  private String emotionCode;
  private String emotionLabel;
  private String triggerMessage;
  private String status;
  private String adminNote;
  private String handledBy;
  private LocalDateTime handledAt;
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

  public String getUsername() {
    return username;
  }

  public void setUsername(String username) {
    this.username = username;
  }

  public Long getConversationId() {
    return conversationId;
  }

  public void setConversationId(Long conversationId) {
    this.conversationId = conversationId;
  }

  public String getConversationTitle() {
    return conversationTitle;
  }

  public void setConversationTitle(String conversationTitle) {
    this.conversationTitle = conversationTitle;
  }

  public String getRiskLevel() {
    return riskLevel;
  }

  public void setRiskLevel(String riskLevel) {
    this.riskLevel = riskLevel;
  }

  public String getEmotionCode() {
    return emotionCode;
  }

  public void setEmotionCode(String emotionCode) {
    this.emotionCode = emotionCode;
  }

  public String getEmotionLabel() {
    return emotionLabel;
  }

  public void setEmotionLabel(String emotionLabel) {
    this.emotionLabel = emotionLabel;
  }

  public String getTriggerMessage() {
    return triggerMessage;
  }

  public void setTriggerMessage(String triggerMessage) {
    this.triggerMessage = triggerMessage;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getAdminNote() {
    return adminNote;
  }

  public void setAdminNote(String adminNote) {
    this.adminNote = adminNote;
  }

  public String getHandledBy() {
    return handledBy;
  }

  public void setHandledBy(String handledBy) {
    this.handledBy = handledBy;
  }

  public LocalDateTime getHandledAt() {
    return handledAt;
  }

  public void setHandledAt(LocalDateTime handledAt) {
    this.handledAt = handledAt;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
