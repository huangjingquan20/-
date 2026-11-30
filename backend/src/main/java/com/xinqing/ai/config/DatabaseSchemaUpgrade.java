package com.xinqing.ai.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 旧库兼容：`schema.sql` 使用 `CREATE TABLE IF NOT EXISTS`，已存在的表不会被补字段，
 * 这里在启动时把缺失的列、新表与初始化情绪演示数据补齐，避免在老库上出现 Unknown column 之类的报错。
 */
@Component
public class DatabaseSchemaUpgrade implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(DatabaseSchemaUpgrade.class);

  private final JdbcTemplate jdbcTemplate;

  public DatabaseSchemaUpgrade(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public void run(String... args) {
    addColumnIfMissing(
      "conversation",
      "name",
      "VARCHAR(100) NULL COMMENT '用户自定义会话名称' AFTER title"
    );
    addColumnIfMissing(
      "conversation",
      "pinned",
      "TINYINT NOT NULL DEFAULT 0 COMMENT '1表示已置顶' AFTER name"
    );
    addColumnIfMissing(
      "sys_user",
      "user_type",
      "INT NOT NULL DEFAULT 0 COMMENT '0普通用户 1管理员' AFTER role"
    );
    addColumnIfMissing(
      "chat_message",
      "article_id",
      "BIGINT NULL COMMENT '推荐的相关知识库文章ID' AFTER content"
    );
    ensureMoodLogTable();
    ensureCrisisAlertTable();
    ensureSecurityAuditLogTable();
    widenEncryptedColumns();
    ensurePerformanceIndexes();
  }

  /** 为支持 AES-256-GCM 密文落库，自动扩容敏感字段列宽（幂等，已扩容则跳过）。 */
  private void widenEncryptedColumns() {
    widenColumnIfNeeded("sys_user", "phone", "varchar", 255, "VARCHAR(255) NULL");
    widenColumnToTextIfVarchar("mood_log", "note", "TEXT NULL COMMENT '心情随笔（AES-256-GCM 加密）'");
    widenColumnToTextIfVarchar(
      "crisis_alert",
      "trigger_message",
      "TEXT NOT NULL COMMENT '触发预警原文（AES-256-GCM 加密）'"
    );
    widenColumnToTextIfVarchar(
      "crisis_alert",
      "admin_note",
      "TEXT NULL COMMENT '管理员跟进备注（AES-256-GCM 加密）'"
    );
    widenTextToMediumText("chat_message", "content", "MEDIUMTEXT NOT NULL");
  }

  private void widenColumnIfNeeded(
    String table,
    String column,
    String expectedDataType,
    int minCharLength,
    String targetDefinition
  ) {
    if (!tableExists(table)) {
      return;
    }
    var rows = jdbcTemplate.queryForList(
      """
      SELECT DATA_TYPE, CHARACTER_MAXIMUM_LENGTH
      FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
      """,
      table,
      column
    );
    if (rows.isEmpty()) {
      return;
    }
    String type = String.valueOf(rows.get(0).get("DATA_TYPE"));
    Object lenObj = rows.get(0).get("CHARACTER_MAXIMUM_LENGTH");
    long len = lenObj instanceof Number n ? n.longValue() : 0L;
    if (expectedDataType.equalsIgnoreCase(type) && len < minCharLength) {
      jdbcTemplate.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " " + targetDefinition);
      log.info("已扩容加密字段 {}.{} -> {}", table, column, targetDefinition);
    }
  }

  private void widenColumnToTextIfVarchar(String table, String column, String targetDefinition) {
    if (!tableExists(table)) {
      return;
    }
    var rows = jdbcTemplate.queryForList(
      """
      SELECT DATA_TYPE
      FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
      """,
      table,
      column
    );
    if (rows.isEmpty()) {
      return;
    }
    String type = String.valueOf(rows.get(0).get("DATA_TYPE"));
    if ("varchar".equalsIgnoreCase(type)) {
      jdbcTemplate.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " " + targetDefinition);
      log.info("已扩容加密字段 {}.{} 为 TEXT", table, column);
    }
  }

  private void widenTextToMediumText(String table, String column, String targetDefinition) {
    if (!tableExists(table)) {
      return;
    }
    var rows = jdbcTemplate.queryForList(
      """
      SELECT DATA_TYPE
      FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
      """,
      table,
      column
    );
    if (rows.isEmpty()) {
      return;
    }
    String type = String.valueOf(rows.get(0).get("DATA_TYPE"));
    if ("text".equalsIgnoreCase(type)) {
      jdbcTemplate.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " " + targetDefinition);
      log.info("已扩容加密字段 {}.{} 为 MEDIUMTEXT", table, column);
    }
  }

  private void ensureSecurityAuditLogTable() {
    if (!tableExists("security_audit_log")) {
      jdbcTemplate.execute(
        """
        CREATE TABLE IF NOT EXISTS security_audit_log (
          id BIGINT PRIMARY KEY AUTO_INCREMENT,
          event_type VARCHAR(48) NOT NULL COMMENT '安全事件类型',
          actor VARCHAR(64) NOT NULL COMMENT '操作者',
          target VARCHAR(128) NOT NULL DEFAULT '-' COMMENT '目标对象',
          client_ip VARCHAR(45) NOT NULL DEFAULT 'unknown' COMMENT '客户端IP',
          detail VARCHAR(500) NULL COMMENT '事件摘要',
          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
          KEY idx_audit_created (created_at),
          KEY idx_audit_event (event_type)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """
      );
      log.info("已自动创建 security_audit_log 安全审计日志表");
    }
  }

  private void ensurePerformanceIndexes() {
    addIndexIfMissing("chat_message", "idx_message_user_time", "(user_id, created_at)");
    addIndexIfMissing("chat_message", "idx_message_created", "(created_at)");
    addIndexIfMissing("conversation", "idx_conversation_created", "(created_at)");
    addIndexIfMissing("conversation", "idx_conversation_updated", "(updated_at)");
    addIndexIfMissing("mood_log", "idx_mood_code", "(mood_code)");
    addIndexIfMissing(
      "crisis_alert",
      "idx_alert_conv_risk_time",
      "(conversation_id, risk_level, created_at)"
    );
  }

  private void addIndexIfMissing(String table, String indexName, String columnsExpr) {
    if (!tableExists(table)) {
      return;
    }
    Integer count = jdbcTemplate.queryForObject(
      """
      SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?
      """,
      Integer.class,
      table,
      indexName
    );
    if (count != null && count > 0) {
      return;
    }
    jdbcTemplate.execute("ALTER TABLE " + table + " ADD INDEX " + indexName + " " + columnsExpr);
    log.info("已为表 {} 补充性能索引 {}", table, indexName);
  }

  private void ensureCrisisAlertTable() {
    if (!tableExists("crisis_alert")) {
      jdbcTemplate.execute(
        """
        CREATE TABLE IF NOT EXISTS crisis_alert (
          id BIGINT PRIMARY KEY AUTO_INCREMENT,
          user_id BIGINT NOT NULL,
          conversation_id BIGINT NULL,
          risk_level VARCHAR(20) NOT NULL DEFAULT 'HIGH' COMMENT 'HIGH高危危机 / MEDIUM中度情绪风险',
          emotion_code VARCHAR(32) NOT NULL DEFAULT 'crisis',
          emotion_label VARCHAR(32) NOT NULL DEFAULT '需要守护',
          trigger_message VARCHAR(500) NOT NULL,
          status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待处理 / FOLLOWED已跟进 / IGNORED已忽略',
          admin_note VARCHAR(500) NULL,
          handled_by VARCHAR(64) NULL,
          handled_at DATETIME NULL,
          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
          KEY idx_alert_status_time (status, created_at),
          KEY idx_alert_user (user_id)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """
      );
      log.info("已自动创建 crisis_alert 情绪与危机预警表");
    }

    Integer existingAlerts = jdbcTemplate.queryForObject(
      "SELECT COUNT(*) FROM crisis_alert",
      Integer.class
    );
    if (existingAlerts != null && existingAlerts == 0 && tableExists("sys_user")) {
      Long demoUserId = jdbcTemplate
        .query(
          "SELECT id FROM sys_user WHERE username = 'user' LIMIT 1",
          (rs, rowNum) -> rs.getLong("id")
        )
        .stream()
        .findFirst()
        .orElse(null);
      Long latestConvId = null;
      if (demoUserId != null && tableExists("conversation")) {
        latestConvId = jdbcTemplate
          .query(
            "SELECT id FROM conversation WHERE user_id = ? ORDER BY id DESC LIMIT 1",
            (rs, rowNum) -> rs.getLong("id"),
            demoUserId
          )
          .stream()
          .findFirst()
          .orElse(null);
      }
      if (demoUserId != null) {
        jdbcTemplate.update(
          """
          INSERT INTO crisis_alert (user_id, conversation_id, risk_level, emotion_code, emotion_label, trigger_message, status, admin_note, handled_by, handled_at, created_at)
          VALUES
            (?, ?, 'MEDIUM', 'insomnia', '深夜未眠', '最近连续好几天凌晨三点都睡不着，心里很慌感觉快撑不住了。', 'PENDING', NULL, NULL, NULL, DATE_SUB(NOW(), INTERVAL 3 HOUR)),
            (?, ?, 'MEDIUM', 'anxious',  '微风紧绷', '汇报压力太大，呼吸发紧，一直在内耗。', 'FOLLOWED', '已核查对话上下文，AI 已推送 4-7-8 呼吸引导与减压文章，用户后续情绪趋于平稳。', 'admin', DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY))
          """,
          demoUserId,
          latestConvId,
          demoUserId,
          latestConvId
        );
        log.info("已初始化 2 条情绪预警示例记录");
      }
    }
  }

  private void ensureMoodLogTable() {
    if (!tableExists("mood_log")) {
      jdbcTemplate.execute(
        """
        CREATE TABLE IF NOT EXISTS mood_log (
          id BIGINT PRIMARY KEY AUTO_INCREMENT,
          user_id BIGINT NOT NULL,
          mood_code VARCHAR(32) NOT NULL COMMENT 'sunny/calm/cloudy/anxious/rainy/tired',
          mood_label VARCHAR(32) NOT NULL,
          intensity INT NOT NULL DEFAULT 3 COMMENT '1-5情绪强度',
          tags VARCHAR(255) NULL COMMENT '逗号分隔的情绪触发标签',
          note VARCHAR(500) NULL COMMENT '心情随笔',
          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
          KEY idx_mood_user_time (user_id, created_at)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """
      );
      log.info("已自动创建 mood_log 情绪手账表");
    }

    Integer existingMoods = jdbcTemplate.queryForObject(
      "SELECT COUNT(*) FROM mood_log",
      Integer.class
    );
    if (existingMoods != null && existingMoods == 0 && tableExists("sys_user")) {
      Long demoUserId = jdbcTemplate
        .query(
          "SELECT id FROM sys_user WHERE username = 'user' LIMIT 1",
          (rs, rowNum) -> rs.getLong("id")
        )
        .stream()
        .findFirst()
        .orElse(null);
      if (demoUserId != null) {
        jdbcTemplate.update(
          """
          INSERT INTO mood_log (user_id, mood_code, mood_label, intensity, tags, note, created_at)
          VALUES
            (?, 'tired',   '疲惫电量低', 3, '加班,睡眠不足', '连续赶了两天方案，晚上脑子转不停，早点洗个热水澡。', DATE_SUB(NOW(), INTERVAL 5 DAY)),
            (?, 'anxious', '微风紧绷',   4, 'DDL,工作压力', '临近汇报有点心慌，跟着4-7-8呼吸法做完三轮平稳多了。', DATE_SUB(NOW(), INTERVAL 4 DAY)),
            (?, 'cloudy',  '多云思绪',   3, '独处,反思',     '中午去公园走了二十分钟，风吹过树叶的声音很治愈。', DATE_SUB(NOW(), INTERVAL 3 DAY)),
            (?, 'calm',    '林间平和',   4, '正念,阅读',     '把大任务拆成15分钟的小块，没有那么害怕开始了。', DATE_SUB(NOW(), INTERVAL 2 DAY)),
            (?, 'sunny',   '心晴朗朗',   5, '完成目标,朋友', '方案顺利通过！和朋友吃了顿热腾腾的晚饭，感觉被充能了。', DATE_SUB(NOW(), INTERVAL 1 DAY))
          """,
          demoUserId,
          demoUserId,
          demoUserId,
          demoUserId,
          demoUserId
        );
        log.info("已为演示用户初始化 5 条情绪手账示例记录");
      }
    }
  }

  private void addColumnIfMissing(String table, String column, String definition) {
    if (!tableExists(table)) {
      return;
    }
    Integer count = jdbcTemplate.queryForObject(
      """
      SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
      """,
      Integer.class,
      table,
      column
    );
    if (count != null && count > 0) {
      return;
    }
    jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    log.info("已为表 {}.{} 补充缺失字段", table, column);
  }

  private boolean tableExists(String table) {
    Integer count = jdbcTemplate.queryForObject(
      """
      SELECT COUNT(*) FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
      """,
      Integer.class,
      table
    );
    return count != null && count > 0;
  }
}
