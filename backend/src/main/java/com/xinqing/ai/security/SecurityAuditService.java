package com.xinqing.ai.security;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 安全审计日志服务：记录高敏感安全事件（登录锁定、强制下线、修改角色、解锁账号、清理缓存等），
 * 落库 security_audit_log 并输出结构化 [AUDIT] 日志，便于运维回溯。
 */
@Service
public class SecurityAuditService {

  private static final Logger log = LoggerFactory.getLogger(SecurityAuditService.class);

  private final JdbcTemplate jdbcTemplate;

  public SecurityAuditService(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  public record AuditRecord(
    Long id,
    String eventType,
    String actor,
    String target,
    String clientIp,
    String detail,
    LocalDateTime createdAt
  ) {}

  public void record(
    String eventType,
    String actor,
    String target,
    String clientIp,
    String detail
  ) {
    String safeEvent = truncate(eventType, 48, "SECURITY_EVENT");
    String safeActor = truncate(actor, 64, "anonymous");
    String safeTarget = truncate(target, 128, "-");
    String safeIp = truncate(clientIp, 45, "unknown");
    String safeDetail = truncate(detail, 500, "");

    log.info(
      "[AUDIT] event={} actor={} target={} ip={} detail={}",
      safeEvent,
      safeActor,
      safeTarget,
      safeIp,
      safeDetail
    );
    try {
      jdbcTemplate.update(
        """
        INSERT INTO security_audit_log (event_type, actor, target, client_ip, detail)
        VALUES (?, ?, ?, ?, ?)
        """,
        safeEvent,
        safeActor,
        safeTarget,
        safeIp,
        safeDetail
      );
    } catch (Exception ex) {
      log.warn("写入安全审计表失败（不影响主流程）：{}", ex.getMessage());
    }
  }

  public List<AuditRecord> listRecent(int limit) {
    int safeLimit = Math.max(1, Math.min(50, limit));
    try {
      return jdbcTemplate.query(
        """
        SELECT id, event_type, actor, target, client_ip, detail, created_at
        FROM security_audit_log
        ORDER BY id DESC
        LIMIT ?
        """,
        (rs, rowNum) -> {
          Timestamp ts = rs.getTimestamp("created_at");
          return new AuditRecord(
            rs.getLong("id"),
            rs.getString("event_type"),
            rs.getString("actor"),
            rs.getString("target"),
            rs.getString("client_ip"),
            rs.getString("detail"),
            ts == null ? null : ts.toLocalDateTime()
          );
        },
        safeLimit
      );
    } catch (Exception ex) {
      log.warn("读取安全审计表失败：{}", ex.getMessage());
      return List.of();
    }
  }

  private String truncate(String val, int max, String fallback) {
    if (val == null || val.isBlank()) {
      return fallback;
    }
    String t = val.trim();
    return t.length() > max ? t.substring(0, max) : t;
  }
}
