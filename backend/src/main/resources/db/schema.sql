CREATE TABLE IF NOT EXISTS knowledge_category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '父分类，0表示根分类',
    name VARCHAR(80) NOT NULL,
    sort INT NOT NULL DEFAULT 0,
    deleted TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_category_parent_name (parent_id, name),
    KEY idx_category_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL UNIQUE,
    email VARCHAR(128) NOT NULL UNIQUE,
    nickname VARCHAR(64),
    phone VARCHAR(255),
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'USER',
    user_type INT NOT NULL DEFAULT 0 COMMENT '0普通用户 1管理员',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS user_token (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    token VARCHAR(64) NOT NULL UNIQUE,
    expires_at DATETIME NOT NULL,
    revoked TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_token_user (user_id),
    KEY idx_token_expire (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS conversation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(100) NOT NULL,
    name VARCHAR(100) NULL COMMENT '用户自定义会话名称',
    pinned TINYINT NOT NULL DEFAULT 0 COMMENT '1表示已置顶',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_conversation_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS chat_message (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    content MEDIUMTEXT NOT NULL,
    article_id BIGINT NULL COMMENT '推荐的相关知识库文章ID',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_message_conversation (conversation_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO knowledge_category (parent_id, name, sort)
VALUES
    (0, '心理健康基础', 10),
    (0, '情绪管理', 20),
    (0, '压力缓解', 30),
    (0, '人际关系', 40);

CREATE TABLE IF NOT EXISTS knowledge_article (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(100) NOT NULL,
    category VARCHAR(50) NOT NULL,
    summary VARCHAR(500) NULL,
    content TEXT NOT NULL,
    author VARCHAR(50) NOT NULL DEFAULT '系统管理员',
    views INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT '已发布' COMMENT '已发布/已下线',
    cover VARCHAR(500) NULL,
    tags VARCHAR(500) NULL COMMENT '逗号分隔的标签',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_article_category (category),
    KEY idx_article_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mood_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    mood_code VARCHAR(32) NOT NULL COMMENT 'sunny/calm/cloudy/anxious/rainy/tired',
    mood_label VARCHAR(32) NOT NULL,
    intensity INT NOT NULL DEFAULT 3 COMMENT '1-5情绪强度',
    tags VARCHAR(255) NULL COMMENT '逗号分隔的情绪触发标签',
    note TEXT NULL COMMENT '心情随笔（AES-256-GCM 加密）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_mood_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS crisis_alert (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    conversation_id BIGINT NULL,
    risk_level VARCHAR(20) NOT NULL DEFAULT 'HIGH' COMMENT 'HIGH高危危机 / MEDIUM中度情绪风险',
    emotion_code VARCHAR(32) NOT NULL DEFAULT 'crisis',
    emotion_label VARCHAR(32) NOT NULL DEFAULT '需要守护',
    trigger_message TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待处理 / FOLLOWED已跟进 / IGNORED已忽略',
    admin_note TEXT NULL,
    handled_by VARCHAR(64) NULL,
    handled_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_alert_status_time (status, created_at),
    KEY idx_alert_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
