package com.xinqing.ai.auth.controller;

import com.xinqing.ai.auth.service.AdminUserService;
import com.xinqing.ai.common.ApiResponse;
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

/** 管理端用户管理接口，挂载在 /api/admin/users 下，强制 ADMIN 角色。 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

  private final AdminUserService adminUserService;

  public AdminUserController(AdminUserService adminUserService) {
    this.adminUserService = adminUserService;
  }

  public record UpdateRoleRequest(String role) {}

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
    @RequestAttribute("userId") Long adminId
  ) {
    int revoked = adminUserService.forceLogout(id, adminId);
    return ApiResponse.success(Map.of("revokedTokens", revoked));
  }

  @PatchMapping("/{id}/role")
  public ApiResponse<Void> updateRole(
    @PathVariable Long id,
    @RequestBody UpdateRoleRequest request,
    @RequestAttribute("userId") Long adminId
  ) {
    adminUserService.updateRole(id, request.role(), adminId);
    return ApiResponse.success(null);
  }
}
