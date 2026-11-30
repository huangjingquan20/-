package com.xinqing.ai.auth.mapper;

import com.xinqing.ai.mood.model.MoodLog;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AdminUserMapper {

  @Select(
    """
    <script>
    SELECT u.id,
           u.username,
           u.email,
           u.nickname,
           u.phone,
           u.role,
           u.user_type AS userType,
           u.created_at AS createdAt,
           COALESCE(c_agg.cnt, 0) AS conversationCount,
           COALESCE(m_agg.cnt, 0) AS messageCount,
           COALESCE(ml_agg.cnt, 0) AS moodCount,
           m_agg.lastActiveAt AS lastActiveAt,
           COALESCE(t_agg.cnt, 0) AS activeTokenCount
    FROM sys_user u
    LEFT JOIN (
      SELECT user_id, COUNT(*) AS cnt FROM conversation GROUP BY user_id
    ) c_agg ON c_agg.user_id = u.id
    LEFT JOIN (
      SELECT user_id, COUNT(*) AS cnt, MAX(created_at) AS lastActiveAt
      FROM chat_message GROUP BY user_id
    ) m_agg ON m_agg.user_id = u.id
    LEFT JOIN (
      SELECT user_id, COUNT(*) AS cnt FROM mood_log GROUP BY user_id
    ) ml_agg ON ml_agg.user_id = u.id
    LEFT JOIN (
      SELECT user_id, COUNT(*) AS cnt FROM user_token
      WHERE revoked = 0 AND expires_at &gt; NOW()
      GROUP BY user_id
    ) t_agg ON t_agg.user_id = u.id
    <where>
      <if test="keyword != null and keyword != ''">
        AND (
          u.username LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR u.nickname LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
          OR u.email LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
        )
      </if>
      <if test="role != null and role != ''">
        AND u.role = #{role}
      </if>
    </where>
    ORDER BY u.created_at DESC, u.id DESC
    LIMIT 200
    </script>
    """
  )
  List<AdminUserRow> findUsers(@Param("keyword") String keyword, @Param("role") String role);

  @Select("SELECT COUNT(*) FROM sys_user")
  int countAllUsers();

  @Select("SELECT COUNT(*) FROM sys_user WHERE role = 'ADMIN'")
  int countAllAdmins();

  @Select("SELECT COUNT(DISTINCT user_id) FROM user_token WHERE revoked = 0 AND expires_at > NOW()")
  int countOnlineUsers();

  @Select(
    """
    SELECT u.id,
           u.username,
           u.email,
           u.nickname,
           u.phone,
           u.role,
           u.user_type AS userType,
           u.created_at AS createdAt,
           (SELECT COUNT(*) FROM conversation c WHERE c.user_id = u.id) AS conversationCount,
           (SELECT COUNT(*) FROM chat_message cm WHERE cm.user_id = u.id) AS messageCount,
           (SELECT COUNT(*) FROM mood_log ml WHERE ml.user_id = u.id) AS moodCount,
           (SELECT MAX(cm.created_at) FROM chat_message cm WHERE cm.user_id = u.id) AS lastActiveAt,
           (SELECT COUNT(*) FROM user_token ut
            WHERE ut.user_id = u.id AND ut.revoked = 0 AND ut.expires_at > NOW()) AS activeTokenCount
    FROM sys_user u
    WHERE u.id = #{id}
    LIMIT 1
    """
  )
  AdminUserRow findUserById(@Param("id") Long id);

  @Select(
    """
    SELECT c.id AS conversationId,
           COALESCE(NULLIF(c.name, ''), NULLIF(c.title, ''), '未命名会话') AS title,
           (SELECT COUNT(*) FROM chat_message cm WHERE cm.conversation_id = c.id) AS messageCount,
           c.updated_at AS updatedAt
    FROM conversation c
    WHERE c.user_id = #{userId}
    ORDER BY c.updated_at DESC, c.id DESC
    LIMIT 8
    """
  )
  List<UserConversationItem> findRecentConversations(@Param("userId") Long userId);

  @Select(
    """
    SELECT id, user_id AS userId, mood_code AS moodCode, mood_label AS moodLabel,
           intensity, tags, note, created_at AS createdAt
    FROM mood_log
    WHERE user_id = #{userId}
    ORDER BY created_at DESC, id DESC
    LIMIT 8
    """
  )
  List<MoodLog> findRecentMoods(@Param("userId") Long userId);

  @Update("UPDATE user_token SET revoked = 1 WHERE user_id = #{userId} AND revoked = 0")
  int revokeAllUserTokens(@Param("userId") Long userId);

  @Update("UPDATE sys_user SET role = #{role}, user_type = #{userType} WHERE id = #{userId}")
  int updateUserRole(
    @Param("userId") Long userId,
    @Param("role") String role,
    @Param("userType") int userType
  );

  class AdminUserRow {

    private Long id;
    private String username;
    private String email;
    private String nickname;
    private String phone;
    private String role;
    private int userType;
    private LocalDateTime createdAt;
    private int conversationCount;
    private int messageCount;
    private int moodCount;
    private LocalDateTime lastActiveAt;
    private int activeTokenCount;

    public boolean isOnline() {
      return activeTokenCount > 0;
    }

    public Long getId() {
      return id;
    }

    public void setId(Long id) {
      this.id = id;
    }

    public String getUsername() {
      return username;
    }

    public void setUsername(String username) {
      this.username = username;
    }

    public String getEmail() {
      return email;
    }

    public void setEmail(String email) {
      this.email = email;
    }

    public String getNickname() {
      return nickname;
    }

    public void setNickname(String nickname) {
      this.nickname = nickname;
    }

    public String getPhone() {
      return phone;
    }

    public void setPhone(String phone) {
      this.phone = phone;
    }

    public String getRole() {
      return role;
    }

    public void setRole(String role) {
      this.role = role;
    }

    public int getUserType() {
      return userType;
    }

    public void setUserType(int userType) {
      this.userType = userType;
    }

    public LocalDateTime getCreatedAt() {
      return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
      this.createdAt = createdAt;
    }

    public int getConversationCount() {
      return conversationCount;
    }

    public void setConversationCount(int conversationCount) {
      this.conversationCount = conversationCount;
    }

    public int getMessageCount() {
      return messageCount;
    }

    public void setMessageCount(int messageCount) {
      this.messageCount = messageCount;
    }

    public int getMoodCount() {
      return moodCount;
    }

    public void setMoodCount(int moodCount) {
      this.moodCount = moodCount;
    }

    public LocalDateTime getLastActiveAt() {
      return lastActiveAt;
    }

    public void setLastActiveAt(LocalDateTime lastActiveAt) {
      this.lastActiveAt = lastActiveAt;
    }

    public int getActiveTokenCount() {
      return activeTokenCount;
    }

    public void setActiveTokenCount(int activeTokenCount) {
      this.activeTokenCount = activeTokenCount;
    }
  }

  class UserConversationItem {

    private Long conversationId;
    private String title;
    private int messageCount;
    private LocalDateTime updatedAt;

    public Long getConversationId() {
      return conversationId;
    }

    public void setConversationId(Long conversationId) {
      this.conversationId = conversationId;
    }

    public String getTitle() {
      return title;
    }

    public void setTitle(String title) {
      this.title = title;
    }

    public int getMessageCount() {
      return messageCount;
    }

    public void setMessageCount(int messageCount) {
      this.messageCount = messageCount;
    }

    public LocalDateTime getUpdatedAt() {
      return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
      this.updatedAt = updatedAt;
    }
  }
}
