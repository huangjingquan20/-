package com.xinqing.ai.mood.mapper;

import com.xinqing.ai.mood.model.MoodLog;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MoodMapper {

  @Insert(
    """
    INSERT INTO mood_log (user_id, mood_code, mood_label, intensity, tags, note)
    VALUES (#{userId}, #{moodCode}, #{moodLabel}, #{intensity}, #{tags}, #{note})
    """
  )
  @Options(useGeneratedKeys = true, keyProperty = "id")
  void insert(MoodLog record);

  @Select(
    """
    SELECT id, user_id AS userId, mood_code AS moodCode, mood_label AS moodLabel,
           intensity, tags, note, created_at AS createdAt
    FROM mood_log
    WHERE user_id = #{userId} AND created_at >= #{since}
    ORDER BY created_at DESC, id DESC
    LIMIT 200
    """
  )
  List<MoodLog> findRecentByUser(
    @Param("userId") Long userId,
    @Param("since") LocalDateTime since
  );

  @Select(
    """
    SELECT id, user_id AS userId, mood_code AS moodCode, mood_label AS moodLabel,
           intensity, tags, note, created_at AS createdAt
    FROM mood_log
    WHERE user_id = #{userId}
    ORDER BY created_at DESC, id DESC
    LIMIT 60
    """
  )
  List<MoodLog> findLatestByUser(@Param("userId") Long userId);

  @Select("SELECT COUNT(*) FROM mood_log WHERE user_id = #{userId}")
  int countByUser(@Param("userId") Long userId);

  @Delete("DELETE FROM mood_log WHERE id = #{id} AND user_id = #{userId}")
  int deleteOwned(@Param("id") Long id, @Param("userId") Long userId);
}
