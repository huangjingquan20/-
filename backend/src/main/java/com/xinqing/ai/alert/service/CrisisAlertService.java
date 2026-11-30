package com.xinqing.ai.alert.service;

import com.xinqing.ai.alert.mapper.CrisisAlertMapper;
import com.xinqing.ai.alert.model.CrisisAlert;
import com.xinqing.ai.cache.RedisKeys;
import com.xinqing.ai.cache.RedisSupport;
import com.xinqing.ai.chat.service.EmotionAnalyzer;
import com.xinqing.ai.security.SensitiveDataCipher;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CrisisAlertService {

  private static final Duration PENDING_COUNT_TTL = Duration.ofSeconds(30);

  private final CrisisAlertMapper alertMapper;
  private final RedisSupport redisSupport;
  private final SensitiveDataCipher sensitiveDataCipher;

  public CrisisAlertService(CrisisAlertMapper alertMapper) {
    this(alertMapper, null, null);
  }

  @Autowired
  public CrisisAlertService(
    CrisisAlertMapper alertMapper,
    RedisSupport redisSupport,
    SensitiveDataCipher sensitiveDataCipher
  ) {
    this.alertMapper = alertMapper;
    this.redisSupport = redisSupport;
    this.sensitiveDataCipher = sensitiveDataCipher;
  }

  public record AlertDashboardResponse(
    long pendingCount,
    long highPendingCount,
    long followedCount,
    long ignoredCount,
    List<CrisisAlert> records
  ) {}

  /** 流式对话触发时自动评估并加密记录风险预警 */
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
    alert.setTriggerMessage(encryptSafe(snippet));
    alert.setStatus("PENDING");
    alertMapper.insert(alert);
    evictAlertCaches();
  }

  @Transactional(readOnly = true)
  public AlertDashboardResponse listAlerts(String status, String riskLevel, String keyword) {
    String cleanStatus = normalizeOptional(status);
    String cleanRisk = normalizeOptional(riskLevel);
    String cleanKw = normalizeOptional(keyword);

    // trigger_message 已 AES-GCM 加密存储，故先拉取状态/风险级别筛选后的记录解密，再执行应用层关键词过滤
    List<CrisisAlert> records = alertMapper.findList(cleanStatus, cleanRisk, null);
    for (CrisisAlert alert : records) {
      alert.setTriggerMessage(decryptSafe(alert.getTriggerMessage()));
      alert.setAdminNote(decryptSafe(alert.getAdminNote()));
    }
    if (cleanKw != null) {
      String kwLower = cleanKw.toLowerCase();
      records = records
        .stream()
        .filter(a ->
          containsIgnoreCase(a.getUsername(), kwLower) ||
          containsIgnoreCase(a.getTriggerMessage(), kwLower) ||
          containsIgnoreCase(a.getEmotionLabel(), kwLower)
        )
        .toList();
    }

    return new AlertDashboardResponse(
      alertMapper.countPending(),
      alertMapper.countHighPending(),
      alertMapper.countFollowed(),
      alertMapper.countIgnored(),
      records
    );
  }

  public long pendingCount() {
    if (redisSupport != null) {
      Optional<String> cached = redisSupport.getString(RedisKeys.ADMIN_PENDING_ALERTS);
      if (cached.isPresent()) {
        try {
          return Long.parseLong(cached.get().trim());
        } catch (NumberFormatException ignored) {
          redisSupport.delete(RedisKeys.ADMIN_PENDING_ALERTS);
        }
      }
    }
    long count = alertMapper.countPending();
    if (redisSupport != null) {
      redisSupport.setString(
        RedisKeys.ADMIN_PENDING_ALERTS,
        String.valueOf(count),
        PENDING_COUNT_TTL
      );
    }
    return count;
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
    String storedNote = note.isEmpty() ? "" : encryptSafe(note);
    int updated = alertMapper.updateStatus(id, status, storedNote, handledBy);
    if (updated == 0) {
      throw new IllegalArgumentException("预警记录不存在");
    }
    evictAlertCaches();
  }

  /** 演示/答辩用：一键生成一条模拟高危预警，便于即时展示闭环流程与红点联动 */
  @Transactional
  public CrisisAlert simulateAlert(Long fallbackUserId) {
    Long targetUserId = alertMapper.findAnyNormalUserId();
    if (targetUserId == null) {
      targetUserId = fallbackUserId;
    }
    Long convId = alertMapper.findLatestConversationId(targetUserId);

    String plainTrigger =
      "【模拟测试预警】感觉一切都没有意义了，晚上彻底崩溃睡不着，很想结束这一切。";
    CrisisAlert alert = new CrisisAlert();
    alert.setUserId(targetUserId);
    alert.setConversationId(convId);
    alert.setRiskLevel("HIGH");
    alert.setEmotionCode("crisis");
    alert.setEmotionLabel("高危守护");
    alert.setTriggerMessage(encryptSafe(plainTrigger));
    alert.setStatus("PENDING");
    alertMapper.insert(alert);
    alert.setTriggerMessage(plainTrigger);
    evictAlertCaches();
    return alert;
  }

  private void evictAlertCaches() {
    if (redisSupport != null) {
      redisSupport.delete(RedisKeys.ADMIN_PENDING_ALERTS, RedisKeys.ADMIN_OVERVIEW);
    }
  }

  private String encryptSafe(String plain) {
    return sensitiveDataCipher == null ? plain : sensitiveDataCipher.encrypt(plain);
  }

  private String decryptSafe(String stored) {
    return sensitiveDataCipher == null ? stored : sensitiveDataCipher.decrypt(stored);
  }

  private boolean containsIgnoreCase(String text, String lowerKeyword) {
    return text != null && text.toLowerCase().contains(lowerKeyword);
  }

  private String normalizeOptional(String s) {
    if (s == null) return null;
    String t = s.trim();
    return t.isEmpty() || "ALL".equalsIgnoreCase(t) ? null : t;
  }
}
