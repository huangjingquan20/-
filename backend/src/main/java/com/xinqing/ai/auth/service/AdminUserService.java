package com.xinqing.ai.auth.service;

import com.xinqing.ai.auth.mapper.AdminUserMapper;
import com.xinqing.ai.mood.model.MoodLog;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {

  private final AdminUserMapper adminUserMapper;

  public AdminUserService(AdminUserMapper adminUserMapper) {
    this.adminUserMapper = adminUserMapper;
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
    String cleanKw = keyword == null || keyword.isBlank() ? null : keyword.trim();
    String cleanRole =
      role == null || role.isBlank() || "ALL".equalsIgnoreCase(role.trim())
        ? null
        : role.trim().toUpperCase();
    List<AdminUserMapper.AdminUserRow> rows = adminUserMapper.findUsers(cleanKw, cleanRole);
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
    return new UserProfileResponse(
      user,
      adminUserMapper.findRecentConversations(userId),
      adminUserMapper.findRecentMoods(userId)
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
    return adminUserMapper.revokeAllUserTokens(targetUserId);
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
    // 切换角色后吊销旧 token，确保新权限立即生效
    adminUserMapper.revokeAllUserTokens(targetUserId);
  }
}
