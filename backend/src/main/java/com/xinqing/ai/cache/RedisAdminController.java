package com.xinqing.ai.cache;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.security.DataMasker;
import com.xinqing.ai.security.RequiresAdmin;
import com.xinqing.ai.security.SecurityAuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理中台「系统与缓存监控」运维接口，受 @RequiresAdmin 与 /api/admin 双重保护。 */
@RequiresAdmin
@RestController
@RequestMapping("/api/admin/system")
public class RedisAdminController {

  private final RedisSupport redisSupport;
  private final SystemMonitorService systemMonitorService;
  private final SecurityAuditService auditService;

  public RedisAdminController(
    RedisSupport redisSupport,
    SystemMonitorService systemMonitorService,
    SecurityAuditService auditService
  ) {
    this.redisSupport = redisSupport;
    this.systemMonitorService = systemMonitorService;
    this.auditService = auditService;
  }

  public record FlushDomainRequest(
    @NotBlank(message = "缓存域不能为空")
    String domain
  ) {}

  public record UnlockAccountRequest(
    @NotBlank(message = "用户名不能为空")
    @Size(max = 64, message = "用户名过长")
    String username
  ) {}

  public record ResetRateLimitRequest(
    @NotBlank(message = "限流域不能为空")
    @Pattern(regexp = "^(?i)(chat|insight)$", message = "仅支持 chat 或 insight")
    String scope,
    @NotNull(message = "用户 ID 不能为空")
    Long userId
  ) {}

  /** 系统与缓存监控完整快照（4 指标 + 4 业务域 + 脱敏 Key 列表 + 依赖健康状态）。 */
  @GetMapping("/monitor")
  public ApiResponse<SystemMonitorService.SystemMonitorResponse> monitor(
    @RequestParam(defaultValue = "all") String domain,
    @RequestParam(required = false) String keyword
  ) {
    return ApiResponse.success(systemMonitorService.getMonitorSnapshot(domain, keyword));
  }

  /** 近期安全审计日志列表（供运维监控页展示）。 */
  @GetMapping("/audit-logs")
  public ApiResponse<List<SecurityAuditService.AuditRecord>> auditLogs(
    @RequestParam(defaultValue = "20") int limit
  ) {
    return ApiResponse.success(auditService.listRecent(limit));
  }

  /** 兼容保留：精简 Redis 状态快照。 */
  @GetMapping("/redis")
  public ApiResponse<RedisSupport.RedisStatusSnapshot> status() {
    return ApiResponse.success(redisSupport.probeStatus());
  }

  /** 脱敏 Key 实时浏览器独立筛选接口。 */
  @GetMapping("/redis/keys")
  public ApiResponse<List<SystemMonitorService.MaskedKeyEntry>> keys(
    @RequestParam(defaultValue = "all") String domain,
    @RequestParam(required = false) String keyword
  ) {
    return ApiResponse.success(systemMonitorService.browseKeys(domain, keyword));
  }

  /** 仅清理业务缓存（xq:kb:* / xq:admin:*），保留登录 Token 与限流计数。 */
  @PostMapping("/redis/flush-cache")
  public ApiResponse<Map<String, Object>> flushBusinessCaches(
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    long deleted = redisSupport.flushBusinessCaches();
    auditService.record(
      "ADMIN_FLUSH_CACHE",
      adminName == null ? "admin" : adminName,
      "business",
      DataMasker.extractClientIp(httpRequest),
      "清理全部业务缓存，删除 Key 数=" + deleted
    );
    RedisSupport.RedisStatusSnapshot snapshot = redisSupport.probeStatus();
    return ApiResponse.success(Map.of("deletedKeys", deleted, "status", snapshot));
  }

  /** 按业务域精准清理缓存：支持 kb / admin / business，严禁清空 auth。 */
  @PostMapping("/redis/flush-domain")
  public ApiResponse<Map<String, Object>> flushDomain(
    @Valid @RequestBody FlushDomainRequest request,
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    long deleted = systemMonitorService.flushDomain(request.domain());
    auditService.record(
      "ADMIN_FLUSH_CACHE",
      adminName == null ? "admin" : adminName,
      request.domain(),
      DataMasker.extractClientIp(httpRequest),
      "按域清理缓存 [" + request.domain() + "]，删除 Key 数=" + deleted
    );
    return ApiResponse.success(Map.of("domain", request.domain(), "deletedKeys", deleted));
  }

  /** 管理员一键解锁因连续输错密码被锁定的账号。 */
  @PostMapping("/auth/unlock")
  public ApiResponse<Void> unlockAccount(
    @Valid @RequestBody UnlockAccountRequest request,
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    systemMonitorService.unlockAccount(request.username());
    auditService.record(
      "ADMIN_UNLOCK_ACCOUNT",
      adminName == null ? "admin" : adminName,
      request.username().trim(),
      DataMasker.extractClientIp(httpRequest),
      "管理员手动解除防爆破登录锁定"
    );
    return ApiResponse.success(null);
  }

  /** 管理员重置指定用户当前的 AI 限流窗口。 */
  @PostMapping("/ratelimit/reset")
  public ApiResponse<Void> resetRateLimit(
    @Valid @RequestBody ResetRateLimitRequest request,
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    systemMonitorService.resetRateLimit(request.scope(), request.userId());
    auditService.record(
      "ADMIN_RESET_RATELIMIT",
      adminName == null ? "admin" : adminName,
      request.scope() + ":user#" + request.userId(),
      DataMasker.extractClientIp(httpRequest),
      "重置用户 AI 频控窗口"
    );
    return ApiResponse.success(null);
  }
}
