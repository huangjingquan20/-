package com.xinqing.ai.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 旧库兼容：`schema.sql` 使用 `CREATE TABLE IF NOT EXISTS`，已存在的表不会被补字段，
 * 这里在启动时把缺失的列和索引补齐，避免在老库上出现 Unknown column 之类的报错。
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
