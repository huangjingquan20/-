package com.xinqing.ai.alert.controller;

import com.xinqing.ai.alert.model.CrisisAlert;
import com.xinqing.ai.alert.service.CrisisAlertService;
import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.security.RequiresAdmin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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

@RequiresAdmin
@RestController
@RequestMapping("/api/admin/alerts")
public class AdminAlertController {

  private final CrisisAlertService alertService;

  public AdminAlertController(CrisisAlertService alertService) {
    this.alertService = alertService;
  }

  public record HandleAlertRequest(
    @NotBlank(message = "处理状态不能为空")
    @Pattern(regexp = "^(?i)(PENDING|FOLLOWED|IGNORED)$", message = "不支持的处理状态")
    String status,
    @Size(max = 500, message = "跟进备注不能超过 500 个字符")
    String adminNote
  ) {}

  @GetMapping
  public ApiResponse<CrisisAlertService.AlertDashboardResponse> list(
    @RequestParam(required = false) String status,
    @RequestParam(required = false) String riskLevel,
    @RequestParam(required = false) String keyword
  ) {
    return ApiResponse.success(alertService.listAlerts(status, riskLevel, keyword));
  }

  @GetMapping("/pending-count")
  public ApiResponse<Map<String, Long>> pendingCount() {
    return ApiResponse.success(Map.of("pendingCount", alertService.pendingCount()));
  }

  @PatchMapping("/{id}")
  public ApiResponse<Void> handle(
    @PathVariable Long id,
    @Valid @RequestBody HandleAlertRequest request,
    @RequestAttribute(value = "username", required = false) String username
  ) {
    String operator = (username == null || username.isBlank()) ? "admin" : username;
    alertService.handleAlert(id, request.status(), request.adminNote(), operator);
    return ApiResponse.success(null);
  }

  @PostMapping("/simulate")
  public ApiResponse<CrisisAlert> simulate(@RequestAttribute("userId") Long userId) {
    return ApiResponse.success(alertService.simulateAlert(userId));
  }
}
