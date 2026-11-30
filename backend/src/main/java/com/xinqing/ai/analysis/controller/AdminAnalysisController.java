package com.xinqing.ai.analysis.controller;

import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse;
import com.xinqing.ai.analysis.service.AnalysisService;
import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.security.RequiresAdmin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理端数据分析接口，@RequiresAdmin 与 /api/admin/** 双重校验管理员角色。 */
@RequiresAdmin
@RestController
@RequestMapping("/api/admin/analysis")
public class AdminAnalysisController {

  private final AnalysisService analysisService;

  public AdminAnalysisController(AnalysisService analysisService) {
    this.analysisService = analysisService;
  }

  @GetMapping("/overview")
  public ApiResponse<AnalysisOverviewResponse> overview() {
    return ApiResponse.success(analysisService.overview());
  }
}
