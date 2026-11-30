package com.xinqing.ai.chat.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ChatMapper {

  @Insert(
    """
    INSERT INTO conversation (user_id, title, name)
    VALUES (#{userId}, #{title}, #{name})
    """
  )
  @Options(useGeneratedKeys = true, keyProperty = "conversationId")
  void createConversation(ChatRecord record);

  @Insert(
    """
    INSERT INTO chat_message (conversation_id, user_id, role, content, article_id)
    VALUES (#{conversationId}, #{userId}, #{role}, #{content}, #{articleId})
    """
  )
  void saveMessage(ChatRecord record);

  @Select(
    """
    SELECT COALESCE(NULLIF(name, ''), NULLIF(title, ''), DATE_FORMAT(created_at, '%Y-%m-%d %H:%i')) AS title
    FROM conversation
    WHERE id = #{conversationId} AND user_id = #{userId}
    LIMIT 1
    """
  )
  String findConversationTitle(
    @Param("conversationId") Long conversationId,
    @Param("userId") Long userId
  );

  @Select(
    """
    SELECT COUNT(*) FROM conversation
    WHERE id = #{conversationId} AND user_id = #{userId}
    """
  )
  int countOwnedConversation(
    @Param("conversationId") Long conversationId,
    @Param("userId") Long userId
  );

  @Update(
    """
    UPDATE conversation
    SET name = #{name}, updated_at = NOW()
    WHERE id = #{conversationId} AND user_id = #{userId}
    """
  )
  int renameConversation(
    @Param("conversationId") Long conversationId,
    @Param("userId") Long userId,
    @Param("name") String name
  );

  @Update(
    """
    UPDATE conversation
    SET updated_at = NOW()
    WHERE id = #{conversationId} AND user_id = #{userId}
    """
  )
  int touchConversation(
    @Param("conversationId") Long conversationId,
    @Param("userId") Long userId
  );

  @Update(
    """
    UPDATE conversation
    SET pinned = #{pinned}
    WHERE id = #{conversationId} AND user_id = #{userId}
    """
  )
  int updatePinned(
    @Param("conversationId") Long conversationId,
    @Param("userId") Long userId,
    @Param("pinned") boolean pinned
  );

  @Delete("DELETE FROM chat_message WHERE conversation_id = #{conversationId}")
  int deleteMessages(@Param("conversationId") Long conversationId);

  @Delete("DELETE FROM conversation WHERE id = #{conversationId} AND user_id = #{userId}")
  int deleteConversation(
    @Param("conversationId") Long conversationId,
    @Param("userId") Long userId
  );

  @Select(
    """
    SELECT cm.id,
           CASE WHEN LOWER(cm.role) IN ('assistant', 'model', 'ai', 'bot') THEN 'assistant' ELSE 'user' END AS role,
           cm.content,
           cm.created_at AS createdAt,
           cm.article_id AS articleId,
           ka.title AS articleTitle,
           ka.summary AS articleSummary,
           ka.category AS articleCategory
    FROM chat_message cm
    LEFT JOIN knowledge_article ka ON cm.article_id = ka.id
    WHERE cm.conversation_id = #{conversationId}
    ORDER BY cm.created_at ASC, cm.id ASC
    """
  )
  List<ConversationMessageRow> findMessages(@Param("conversationId") Long conversationId);

  /**
   * 取最近 size 条消息（beforeId 不为空时取它之前的一页），
   * 先按 id 倒序取再正序返回，避免长会话一次性全量加载。
   */
  @Select(
    """
    <script>
    SELECT * FROM (
      SELECT cm.id,
             CASE WHEN LOWER(cm.role) IN ('assistant', 'model', 'ai', 'bot') THEN 'assistant' ELSE 'user' END AS role,
             cm.content,
             cm.created_at AS createdAt,
             cm.article_id AS articleId,
             ka.title AS articleTitle,
             ka.summary AS articleSummary,
             ka.category AS articleCategory
      FROM chat_message cm
      LEFT JOIN knowledge_article ka ON cm.article_id = ka.id
      WHERE cm.conversation_id = #{conversationId}
      <if test="beforeId != null">AND cm.id &lt; #{beforeId}</if>
      ORDER BY cm.id DESC
      LIMIT #{limit}
    ) recent
    ORDER BY recent.id ASC
    </script>
    """
  )
  List<ConversationMessageRow> findRecentMessages(
    @Param("conversationId") Long conversationId,
    @Param("beforeId") Long beforeId,
    @Param("limit") int limit
  );

  @Select(
    """
    SELECT content FROM chat_message
    WHERE conversation_id = #{conversationId} AND LOWER(role) = 'user'
    ORDER BY id DESC
    LIMIT 1
    """
  )
  String findLastUserMessage(@Param("conversationId") Long conversationId);

  @Select(
    """
    SELECT id,
           CASE WHEN LOWER(role) IN ('assistant', 'model', 'ai', 'bot') THEN 'assistant' ELSE 'user' END AS role,
           content,
           created_at AS createdAt
    FROM chat_message
    WHERE conversation_id = #{conversationId}
    ORDER BY id DESC
    LIMIT 1
    """
  )
  ConversationMessageRow findLastMessage(@Param("conversationId") Long conversationId);

  @Delete("DELETE FROM chat_message WHERE id = #{messageId}")
  int deleteMessage(@Param("messageId") Long messageId);

  @Select(
    """
    SELECT c.id AS conversationId, u.username, c.created_at AS startedAt,
           (SELECT COUNT(*) FROM chat_message cm WHERE cm.conversation_id = c.id) AS messageCount
    FROM conversation c
    JOIN sys_user u ON u.id = c.user_id
    WHERE c.id = #{conversationId}
    LIMIT 1
    """
  )
  ConversationDetailRow findConversationDetail(@Param("conversationId") Long conversationId);

  @Select(
    """
    SELECT id, user_id AS userId,
           COALESCE(NULLIF(name, ''), NULLIF(title, ''), DATE_FORMAT(created_at, '%Y-%m-%d %H:%i')) AS title,
           pinned, created_at AS createdAt, updated_at AS updatedAt
    FROM conversation
    WHERE user_id = #{userId}
    ORDER BY pinned DESC, updated_at DESC, id DESC
    LIMIT 200
    """
  )
  List<ConversationSummary> findConversationsByUser(@Param("userId") Long userId);

  @Select(
    """
    <script>
    SELECT c.id AS conversationId, c.user_id AS userId, u.username,
           COALESCE(NULLIF(c.name, ''), NULLIF(c.title, ''), '未命名会话') AS title,
           c.created_at AS startedAt, c.updated_at AS updatedAt,
           (SELECT COUNT(*) FROM chat_message cm WHERE cm.conversation_id = c.id) AS messageCount,
           (SELECT TIMESTAMPDIFF(MINUTE, MIN(cm.created_at), MAX(cm.created_at))
            FROM chat_message cm WHERE cm.conversation_id = c.id) AS durationMinutes
    FROM conversation c
    JOIN sys_user u ON u.id = c.user_id
    <where>
      <if test="keyword != null and keyword != ''">
        AND (
          u.username LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR c.title LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR c.name LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
        )
      </if>
      <if test="activeOnly != null and activeOnly == true">
        AND c.updated_at &gt;= #{activeSince}
      </if>
      <if test="activeOnly != null and activeOnly == false">
        AND c.updated_at &lt; #{activeSince}
      </if>
    </where>
    ORDER BY c.updated_at DESC, c.id DESC
    LIMIT #{limit} OFFSET #{offset}
    </script>
    """
  )
  List<ConversationAdminRow> findAdminConversationPage(
    @Param("keyword") String keyword,
    @Param("activeOnly") Boolean activeOnly,
    @Param("activeSince") LocalDateTime activeSince,
    @Param("limit") int limit,
    @Param("offset") int offset
  );

  @Select(
    """
    <script>
    SELECT COUNT(*)
    FROM conversation c
    JOIN sys_user u ON u.id = c.user_id
    <where>
      <if test="keyword != null and keyword != ''">
        AND (
          u.username LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR c.title LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR c.name LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
        )
      </if>
      <if test="activeOnly != null and activeOnly == true">
        AND c.updated_at &gt;= #{activeSince}
      </if>
      <if test="activeOnly != null and activeOnly == false">
        AND c.updated_at &lt; #{activeSince}
      </if>
    </where>
    </script>
    """
  )
  long countAdminConversations(
    @Param("keyword") String keyword,
    @Param("activeOnly") Boolean activeOnly,
    @Param("activeSince") LocalDateTime activeSince
  );

  /** 导出用：和分页查询同样的筛选条件，但不分页，上限由调用方给出。 */
  @Select(
    """
    <script>
    SELECT c.id AS conversationId, c.user_id AS userId, u.username,
           COALESCE(NULLIF(c.name, ''), NULLIF(c.title, ''), '未命名会话') AS title,
           c.created_at AS startedAt, c.updated_at AS updatedAt,
           (SELECT COUNT(*) FROM chat_message cm WHERE cm.conversation_id = c.id) AS messageCount,
           (SELECT TIMESTAMPDIFF(MINUTE, MIN(cm.created_at), MAX(cm.created_at))
            FROM chat_message cm WHERE cm.conversation_id = c.id) AS durationMinutes
    FROM conversation c
    JOIN sys_user u ON u.id = c.user_id
    <where>
      <if test="keyword != null and keyword != ''">
        AND (
          u.username LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR c.title LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR c.name LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
        )
      </if>
      <if test="activeOnly != null and activeOnly == true">
        AND c.updated_at &gt;= #{activeSince}
      </if>
      <if test="activeOnly != null and activeOnly == false">
        AND c.updated_at &lt; #{activeSince}
      </if>
    </where>
    ORDER BY c.updated_at DESC, c.id DESC
    LIMIT #{limit}
    </script>
    """
  )
  List<ConversationAdminRow> findAdminConversations(
    @Param("keyword") String keyword,
    @Param("activeOnly") Boolean activeOnly,
    @Param("activeSince") LocalDateTime activeSince,
    @Param("limit") int limit
  );

  class ChatRecord {

    private Long conversationId;
    private Long userId;
    private String title;
    private String name;
    private String role;
    private String content;
    private Long articleId;

    public Long getArticleId() {
      return articleId;
    }

    public void setArticleId(Long articleId) {
      this.articleId = articleId;
    }

    public Long getConversationId() {
      return conversationId;
    }

    public void setConversationId(Long conversationId) {
      this.conversationId = conversationId;
    }

    public Long getUserId() {
      return userId;
    }

    public void setUserId(Long userId) {
      this.userId = userId;
    }

    public String getTitle() {
      return title;
    }

    public void setTitle(String title) {
      this.title = title;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public String getRole() {
      return role;
    }

    public void setRole(String role) {
      this.role = role;
    }

    public String getContent() {
      return content;
    }

    public void setContent(String content) {
      this.content = content;
    }
  }

  class ConversationMessageRow {

    private Long id;
    private String role;
    private String content;
    private LocalDateTime createdAt;
    private Long articleId;
    private String articleTitle;
    private String articleSummary;
    private String articleCategory;

    public Long getArticleId() {
      return articleId;
    }

    public void setArticleId(Long articleId) {
      this.articleId = articleId;
    }

    public String getArticleTitle() {
      return articleTitle;
    }

    public void setArticleTitle(String articleTitle) {
      this.articleTitle = articleTitle;
    }

    public String getArticleSummary() {
      return articleSummary;
    }

    public void setArticleSummary(String articleSummary) {
      this.articleSummary = articleSummary;
    }

    public String getArticleCategory() {
      return articleCategory;
    }

    public void setArticleCategory(String articleCategory) {
      this.articleCategory = articleCategory;
    }

    public Long getId() {
      return id;
    }

    public void setId(Long id) {
      this.id = id;
    }

    public String getRole() {
      return role;
    }

    public void setRole(String role) {
      this.role = role;
    }

    public String getContent() {
      return content;
    }

    public void setContent(String content) {
      this.content = content;
    }

    public LocalDateTime getCreatedAt() {
      return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
      this.createdAt = createdAt;
    }
  }

  class ConversationDetailRow {

    private Long conversationId;
    private String username;
    private LocalDateTime startedAt;
    private int messageCount;

    public Long getConversationId() {
      return conversationId;
    }

    public void setConversationId(Long conversationId) {
      this.conversationId = conversationId;
    }

    public String getUsername() {
      return username;
    }

    public void setUsername(String username) {
      this.username = username;
    }

    public LocalDateTime getStartedAt() {
      return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
      this.startedAt = startedAt;
    }

    public int getMessageCount() {
      return messageCount;
    }

    public void setMessageCount(int messageCount) {
      this.messageCount = messageCount;
    }
  }

  class ConversationAdminRow {

    private Long conversationId;
    private Long userId;
    private String username;
    private String title;
    private LocalDateTime startedAt;
    private LocalDateTime updatedAt;
    private int messageCount;
    private Integer durationMinutes;

    public Long getConversationId() {
      return conversationId;
    }

    public void setConversationId(Long conversationId) {
      this.conversationId = conversationId;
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

    public String getTitle() {
      return title;
    }

    public void setTitle(String title) {
      this.title = title;
    }

    public LocalDateTime getStartedAt() {
      return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
      this.startedAt = startedAt;
    }

    public LocalDateTime getUpdatedAt() {
      return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
      this.updatedAt = updatedAt;
    }

    public int getMessageCount() {
      return messageCount;
    }

    public void setMessageCount(int messageCount) {
      this.messageCount = messageCount;
    }

    public Integer getDurationMinutes() {
      return durationMinutes;
    }

    public void setDurationMinutes(Integer durationMinutes) {
      this.durationMinutes = durationMinutes;
    }
  }

  class ConversationSummary {

    private Long id;
    private Long userId;
    private String title;
    private boolean pinned;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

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

    public String getTitle() {
      return title;
    }

    public void setTitle(String title) {
      this.title = title;
    }

    public boolean isPinned() {
      return pinned;
    }

    public void setPinned(boolean pinned) {
      this.pinned = pinned;
    }

    public LocalDateTime getCreatedAt() {
      return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
      this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
      return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
      this.updatedAt = updatedAt;
    }
  }
}