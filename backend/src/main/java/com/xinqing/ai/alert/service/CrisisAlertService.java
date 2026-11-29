package com.xinqing.ai.alert.service;

import com.xinqing.ai.alert.mapper.CrisisAlertMapper;
import com.xinqing.ai.alert.model.CrisisAlert;
import com.xinqing.ai.chat.service.EmotionAnalyzer;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CrisisAlertService {

  private final CrisisAlertMapper alertMapper;

  public CrisisAlertService(CrisisAlertMapper alertMapper) {
    this.alertMapper = alertMapper;
  }

  public record AlertDashboardResponse(
    long pendingCount,
    long highPendingCount,
    long followedCount,
    long ignoredCount,
    List<CrisisAlert> records
  ) {}

  /** 流式对话触发时自动评估并记录风险预警 */
  @Transactional
  public void recordFromSignal(
    Long userId,
    Long conversationId,
    String userMessage,
    EmotionAnalyzer.EmotionSignal signal
  ) {
    if (signal == null || userMessage == null || userMessage.isBlank()) {
      return;
    }
    String riskLevel = null;
    if (signal.crisis()) {
      riskLevel = "HIGH";
    } else if (
      signal.breathSuggested() &&
      ("insomnia".equals(signal.code()) || "anxious".equals(signal.code())) &&
      userMessage.length() >= 10
    ) {
      riskLevel = "MEDIUM";
    }
    if (riskLevel == null) {
      return;
    }
    if (
      conversationId != null &&
      !"HIGH".equals(riskLevel) &&
      alertMapper.countRecentSimilar(conversationId, riskLevel) > 0
    ) {
      return;
    }

    String snippet = userMessage.trim();
    if (snippet.length() > 480) {
      snippet = snippet.substring(0, 480);
    }

    CrisisAlert alert = new CrisisAlert();
    alert.setUserId(userId);
    alert.setConversationId(conversationId);
    alert.setRiskLevel(riskLevel);
    alert.setEmotionCode(signal.code());
    alert.setEmotionLabel(signal.label());
    alert.setTriggerMessage(snippet);
    alert.setStatus("PENDING");
    alertMapper.insert(alert);
  }

  @Transactional(readOnly = true)
  public AlertDashboardResponse listAlerts(String status, String riskLevel, String keyword) {
    String cleanStatus = normalizeOptional(status);
    String cleanRisk = normalizeOptional(riskLevel);
    String cleanKw = normalizeOptional(keyword);
    return new AlertDashboardResponse(
      alertMapper.countPending(),
      alertMapper.countHighPending(),
      alertMapper.countFollowed(),
      alertMapper.countIgnored(),
      alertMapper.findList(cleanStatus, cleanRisk, cleanKw)
    );
  }

  public long pendingCount() {
    return alertMapper.countPending();
  }

  @Transactional
  public void handleAlert(Long id, String rawStatus, String adminNote, String handledBy) {
    String status = rawStatus == null ? "" : rawStatus.trim().toUpperCase();
    if (!List.of("PENDING", "FOLLOWED", "IGNORED").contains(status)) {
      throw new IllegalArgumentException("不支持的处理状态：" + rawStatus);
    }
    String note = adminNote == null ? "" : adminNote.trim();
    if (note.length() > 500) {
      note = note.substring(0, 500);
    }
    int updated = alertMapper.updateStatus(id, status, note, handledBy);
    if (updated == 0) {
      throw new IllegalArgumentException("预警记录不存在");
    }
  }

  /** 演示/答辩用：一键生成一条模拟高危预警，便于即时展示闭环流程与红点联动 */
  @Transactional
  public CrisisAlert simulateAlert(Long fallbackUserId) {
    Long targetUserId = alertMapper.findAnyNormalUserId();
    if (targetUserId == null) {
      targetUserId = fallbackUserId;
    }
    Long convId = alertMapper.findLatestConversationId(targetUserId);

    CrisisAlert alert = new CrisisAlert();
    alert.setUserId(targetUserId);
    alert.setConversationId(convId);
    alert.setRiskLevel("HIGH");
    alert.setEmotionCode("crisis");
    alert.setEmotionLabel("高危守护");
    alert.setTriggerMessage("【模拟测试预警】感觉一切都没有意义了，晚上彻底崩溃睡不着，很想结束这一切。");
    alert.setStatus("PENDING");
    alertMapper.insert(alert);
    return alert;
  }

  private String normalizeOptional(String s) {
    if (s == null) return null;
    String t = s.trim();
    return t.isEmpty() || "ALL".equalsIgnoreCase(t) ? null : t;
  }
}
