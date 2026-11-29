package com.xinqing.ai.alert.mapper;

import com.xinqing.ai.alert.model.CrisisAlert;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CrisisAlertMapper {

  @Insert(
    """
    INSERT INTO crisis_alert (user_id, conversation_id, risk_level, emotion_code, emotion_label, trigger_message, status)
    VALUES (#{userId}, #{conversationId}, #{riskLevel}, #{emotionCode}, #{emotionLabel}, #{triggerMessage}, #{status})
    """
  )
  @Options(useGeneratedKeys = true, keyProperty = "id")
  void insert(CrisisAlert alert);

  @Select(
    """
    <script>
    SELECT a.id,
           a.user_id AS userId,
           COALESCE(u.username, '未知用户') AS username,
           a.conversation_id AS conversationId,
           COALESCE(NULLIF(c.name, ''), NULLIF(c.title, ''), '未关联会话') AS conversationTitle,
           a.risk_level AS riskLevel,
           a.emotion_code AS emotionCode,
           a.emotion_label AS emotionLabel,
           a.trigger_message AS triggerMessage,
           a.status,
           a.admin_note AS adminNote,
           a.handled_by AS handledBy,
           a.handled_at AS handledAt,
           a.created_at AS createdAt
    FROM crisis_alert a
    LEFT JOIN sys_user u ON u.id = a.user_id
    LEFT JOIN conversation c ON c.id = a.conversation_id
    <where>
      <if test="status != null and status != ''">
        AND a.status = #{status}
      </if>
      <if test="riskLevel != null and riskLevel != ''">
        AND a.risk_level = #{riskLevel}
      </if>
      <if test="keyword != null and keyword != ''">
        AND (
          u.username LIKE CONCAT('%', #{keyword}, '%')
          OR a.trigger_message LIKE CONCAT('%', #{keyword}, '%')
          OR a.emotion_label LIKE CONCAT('%', #{keyword}, '%')
        )
      </if>
    </where>
    ORDER BY
      CASE a.status WHEN 'PENDING' THEN 0 WHEN 'FOLLOWED' THEN 1 ELSE 2 END,
      CASE a.risk_level WHEN 'HIGH' THEN 0 ELSE 1 END,
      a.created_at DESC
    LIMIT 100
    </script>
    """
  )
  List<CrisisAlert> findList(
    @Param("status") String status,
    @Param("riskLevel") String riskLevel,
    @Param("keyword") String keyword
  );

  @Select("SELECT COUNT(*) FROM crisis_alert WHERE status = 'PENDING'")
  long countPending();

  @Select("SELECT COUNT(*) FROM crisis_alert WHERE status = 'PENDING' AND risk_level = 'HIGH'")
  long countHighPending();

  @Select("SELECT COUNT(*) FROM crisis_alert WHERE status = 'FOLLOWED'")
  long countFollowed();

  @Select("SELECT COUNT(*) FROM crisis_alert WHERE status = 'IGNORED'")
  long countIgnored();

  @Select(
    """
    SELECT COUNT(*) FROM crisis_alert
    WHERE conversation_id = #{conversationId}
      AND risk_level = #{riskLevel}
      AND created_at >= DATE_SUB(NOW(), INTERVAL 30 MINUTE)
    """
  )
  int countRecentSimilar(
    @Param("conversationId") Long conversationId,
    @Param("riskLevel") String riskLevel
  );

  @Update(
    """
    UPDATE crisis_alert
    SET status = #{status},
        admin_note = #{adminNote},
        handled_by = CASE WHEN #{status} = 'PENDING' THEN NULL ELSE #{handledBy} END,
        handled_at = CASE WHEN #{status} = 'PENDING' THEN NULL ELSE NOW() END
    WHERE id = #{id}
    """
  )
  int updateStatus(
    @Param("id") Long id,
    @Param("status") String status,
    @Param("adminNote") String adminNote,
    @Param("handledBy") String handledBy
  );

  @Select("SELECT id FROM sys_user WHERE LOWER(role) = 'user' ORDER BY id ASC LIMIT 1")
  Long findAnyNormalUserId();

  @Select("SELECT id FROM conversation WHERE user_id = #{userId} ORDER BY id DESC LIMIT 1")
  Long findLatestConversationId(@Param("userId") Long userId);
}
