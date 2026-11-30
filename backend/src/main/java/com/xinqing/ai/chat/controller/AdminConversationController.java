package com.xinqing.ai.chat.controller;

import com.xinqing.ai.chat.dto.AdminConversationResponse;
import com.xinqing.ai.chat.dto.ConversationDetailResponse;
import com.xinqing.ai.chat.service.AdminConversationService;
import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.common.PageResponse;
import com.xinqing.ai.security.DataMasker;
import com.xinqing.ai.security.RequiresAdmin;
import com.xinqing.ai.security.SecurityAuditService;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理端咨询记录接口，@RequiresAdmin 与 /api/admin/** 双重校验管理员角色。 */
@RequiresAdmin
@RestController
@RequestMapping("/api/admin/conversations")
public class AdminConversationController {

  private final AdminConversationService adminConversationService;
  private final SecurityAuditService auditService;

  public AdminConversationController(
    AdminConversationService adminConversationService,
    SecurityAuditService auditService
  ) {
    this.adminConversationService = adminConversationService;
    this.auditService = auditService;
  }

  @GetMapping
  public ApiResponse<PageResponse<AdminConversationResponse>> list(
    @RequestParam(required = false) String keyword,
    @RequestParam(required = false) String status,
    @RequestParam(defaultValue = "1") int page,
    @RequestParam(defaultValue = "10") int size
  ) {
    return ApiResponse.success(adminConversationService.findPage(keyword, status, page, size));
  }

  @GetMapping("/{conversationId}")
  public ApiResponse<ConversationDetailResponse> detail(
    @PathVariable Long conversationId,
    @RequestAttribute(value = "username", required = false) String adminName,
    HttpServletRequest httpRequest
  ) {
    ConversationDetailResponse detail = adminConversationService.findById(conversationId);
    auditService.record(
      "ADMIN_VIEW_CONVERSATION",
      adminName == null ? "admin" : adminName,
      "conversation#" + conversationId,
      DataMasker.extractClientIp(httpRequest),
      "查阅用户「" + detail.username() + "」的心理咨询详情（实时解密）"
    );
    return ApiResponse.success(detail);
  }

  /** 导出当前筛选条件下的全部记录为 CSV，不再受分页大小限制。 */
  @GetMapping("/export")
  public ResponseEntity<byte[]> export(
    @RequestParam(required = false) String keyword,
    @RequestParam(required = false) String status
  ) {
    String csv = "\uFEFF" + adminConversationService.exportCsv(keyword, status);
    String filename = "consultations-" + LocalDate.now() + ".csv";
    return ResponseEntity
      .ok()
      .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8")
      .header(
        HttpHeaders.CONTENT_DISPOSITION,
        ContentDisposition
          .attachment()
          .filename(filename, StandardCharsets.UTF_8)
          .build()
          .toString()
      )
      .body(csv.getBytes(StandardCharsets.UTF_8));
  }
}
