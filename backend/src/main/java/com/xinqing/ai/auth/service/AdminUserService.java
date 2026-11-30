package com.xinqing.ai.auth.service;

import com.xinqing.ai.auth.mapper.AdminUserMapper;
import com.xinqing.ai.mood.model.MoodLog;
import com.xinqing.ai.security.DataMasker;
import com.xinqing.ai.security.SensitiveDataCipher;
import com.xinqing.ai.security.SqlLikeEscape;
import com.xinqing.ai.security.TokenSessionCache;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {

  private final AdminUserMapper adminUserMapper;
  private final TokenSessionCache tokenSessionCache;
  private final SensitiveDataCipher sensitiveDataCipher;

  public AdminUserService(
    AdminUserMapper adminUserMapper,
    TokenSessionCache tokenSessionCache,
    SensitiveDataCipher sensitiveDataCipher
  ) {
    this.adminUserMapper = adminUserMapper;
    this.tokenSessionCache = tokenSessionCache;
    this.sensitiveDataCipher = sensitiveDataCipher;
  }

  public record UserListResponse(
    int totalCount,
    int onlineCount,
    int adminCount,
    List<AdminUserMapper.AdminUserRow> users
  ) {}

  public record UserProfileResponse(
    AdminUserMapper.AdminUserRow user,
    List<AdminUserMapper.UserConversationItem> recentConversations,
    List<MoodLog> recentMoods
  ) {}

  @Transactional(readOnly = true)
  public UserListResponse listUsers(String keyword, String role) {
    String cleanKw = SqlLikeEscape.escape(keyword);
    String cleanRole =
      role == null || role.isBlank() || "ALL".equalsIgnoreCase(role.trim())
        ? null
        : role.trim().toUpperCase();
    List<AdminUserMapper.AdminUserRow> rows = adminUserMapper.findUsers(cleanKw, cleanRole);
    rows.forEach(this::sanitizeUserRow);
    return new UserListResponse(
      adminUserMapper.countAllUsers(),
      adminUserMapper.countOnlineUsers(),
      adminUserMapper.countAllAdmins(),
      rows
    );
  }

  @Transactional(readOnly = true)
  public UserProfileResponse getProfile(Long userId) {
    AdminUserMapper.AdminUserRow user = adminUserMapper.findUserById(userId);
    if (user == null) {
      throw new IllegalArgumentException("用户不存在");
    }
    sanitizeUserRow(user);
    List<MoodLog> recentMoods = adminUserMapper.findRecentMoods(userId);
    for (MoodLog mood : recentMoods) {
      if (mood.getNote() != null && !mood.getNote().isEmpty()) {
        mood.setNote(sensitiveDataCipher.decrypt(mood.getNote()));
      }
    }
    return new UserProfileResponse(
      user,
      adminUserMapper.findRecentConversations(userId),
      recentMoods
    );
  }

  @Transactional
  public int forceLogout(Long targetUserId, Long currentAdminId) {
    if (Objects.equals(targetUserId, currentAdminId)) {
      throw new IllegalArgumentException("不能强制下线当前登录的管理员账号");
    }
    AdminUserMapper.AdminUserRow user = adminUserMapper.findUserById(targetUserId);
    if (user == null) {
      throw new IllegalArgumentException("用户不存在");
    }
    int revoked = adminUserMapper.revokeAllUserTokens(targetUserId);
    tokenSessionCache.revokeAllUserTokens(targetUserId);
    return revoked;
  }

  @Transactional
  public void updateRole(Long targetUserId, String rawRole, Long currentAdminId) {
    if (Objects.equals(targetUserId, currentAdminId)) {
      throw new IllegalArgumentException("为防止权限锁死，不能修改当前登录管理员自身的角色");
    }
    String role = rawRole == null ? "" : rawRole.trim().toUpperCase();
    if (!List.of("USER", "ADMIN").contains(role)) {
      throw new IllegalArgumentException("不支持的角色类型：" + rawRole);
    }
    AdminUserMapper.AdminUserRow user = adminUserMapper.findUserById(targetUserId);
    if (user == null) {
      throw new IllegalArgumentException("用户不存在");
    }
    int userType = "ADMIN".equals(role) ? 1 : 0;
    adminUserMapper.updateUserRole(targetUserId, role, userType);
    // 切换角色后双端吊销旧 token，确保新权限立即生效
    adminUserMapper.revokeAllUserTokens(targetUserId);
    tokenSessionCache.revokeAllUserTokens(targetUserId);
  }

  /** 对后台展示的手机号（先解密后打码）与邮箱执行脱敏保护，减少个人身份信息暴露面。 */
  private void sanitizeUserRow(AdminUserMapper.AdminUserRow row) {
    if (row == null) {
      return;
    }
    if (row.getPhone() != null && !row.getPhone().isBlank()) {
      String plainPhone = sensitiveDataCipher.decrypt(row.getPhone());
      row.setPhone(DataMasker.maskPhone(plainPhone));
    }
    if (row.getEmail() != null && !row.getEmail().isBlank()) {
      row.setEmail(DataMasker.maskEmail(row.getEmail()));
    }
  }
}
