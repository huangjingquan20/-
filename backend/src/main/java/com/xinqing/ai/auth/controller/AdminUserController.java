package com.xinqing.ai.auth.controller;

import com.xinqing.ai.auth.service.AdminUserService;
import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.security.DataMasker;
import com.xinqing.ai.security.RequiresAdmin;
import com.xinqing.ai.security.SecurityAuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理端用户管理接口，@RequiresAdmin 与 /api/admin 前缀双重强制 ADMIN 角色。 */
@RequiresAdmin
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

  private final AdminUserService adminUserService;
  private final SecurityAuditService auditService;

  public AdminUserController(
    AdminUserService adminUserService,
    SecurityAuditService auditService
  ) {
    this.adminUserService = adminUserService;
    this.auditService = auditService;
  }

  public record UpdateRoleRequest(
    @NotBlank(message = "角色不能为空")
    @Pattern(regexp = "^(?i)(USER|ADMIN)$", message = "角色仅支持 USER 或 ADMIN")
    String role
  ) {}

  @GetMapping
  public ApiResponse<AdminUserService.UserListResponse> list(
    @RequestParam(required = false) String keyword,
    @RequestParam(required = false) String role
  ) {
    return ApiResponse.success(adminUserService.listUsers(keyword, role));
  }

  @GetMapping("/{id}/profile")
  public ApiResponse<AdminUserService.UserProfileResponse> profile(@PathVariable Long id) {
    return ApiResponse.success(adminUserService.getProfile(id));
  }

  @PostMapping("/{id}/force-logout")
  public ApiResponse<Map<String, Integer>> forceLogout(
    @PathVariable Long id,
    @RequestAttribute("userId") Long adminId,
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    int revoked = adminUserService.forceLogout(id, adminId);
    auditService.record(
      "ADMIN_FORCE_LOGOUT",
      adminName == null ? "admin#" + adminId : adminName,
      "user#" + id,
      DataMasker.extractClientIp(httpRequest),
      "强制吊销在线令牌数=" + revoked
    );
    return ApiResponse.success(Map.of("revokedTokens", revoked));
  }

  @PatchMapping("/{id}/role")
  public ApiResponse<Void> updateRole(
    @PathVariable Long id,
    @Valid @RequestBody UpdateRoleRequest request,
    @RequestAttribute("userId") Long adminId,
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    adminUserService.updateRole(id, request.role(), adminId);
    auditService.record(
      "ADMIN_ROLE_CHANGE",
      adminName == null ? "admin#" + adminId : adminName,
      "user#" + id,
      DataMasker.extractClientIp(httpRequest),
      "目标角色调整为 " + request.role().toUpperCase() + "（旧令牌已同步吊销）"
    );
    return ApiResponse.success(null);
  }
}
