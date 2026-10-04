package com.xinqing.ai.auth.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 登录令牌台账：只存 fingerprint，用于退出登录时真正吊销令牌。 */
@Mapper
public interface TokenMapper {

  @Insert(
    "INSERT INTO user_token (user_id, token, expires_at) VALUES (#{userId}, #{token}, #{expiresAt})"
  )
  void save(
    @Param("userId") Long userId,
    @Param("token") String token,
    @Param("expiresAt") LocalDateTime expiresAt
  );

  @Select(
    """
    SELECT COUNT(*) FROM user_token
    WHERE token = #{token} AND revoked = 0 AND expires_at > NOW()
    """
  )
  int countActive(@Param("token") String token);

  @Update("UPDATE user_token SET revoked = 1 WHERE token = #{token}")
  int revoke(@Param("token") String token);

  @Delete("DELETE FROM user_token WHERE expires_at < NOW()")
  int purgeExpired();
}
