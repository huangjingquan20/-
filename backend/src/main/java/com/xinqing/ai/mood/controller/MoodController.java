package com.xinqing.ai.mood.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.mood.dto.CreateMoodRequest;
import com.xinqing.ai.mood.dto.MoodOverviewResponse;
import com.xinqing.ai.mood.model.MoodLog;
import com.xinqing.ai.mood.service.MoodService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mood")
public class MoodController {

  private final MoodService moodService;

  public MoodController(MoodService moodService) {
    this.moodService = moodService;
  }

  @PostMapping
  public ApiResponse<MoodLog> create(
    @RequestAttribute("userId") Long userId,
    @Valid @RequestBody CreateMoodRequest request
  ) {
    return ApiResponse.success(moodService.recordMood(userId, request));
  }

  @GetMapping("/overview")
  public ApiResponse<MoodOverviewResponse> overview(
    @RequestAttribute("userId") Long userId,
    @RequestParam(defaultValue = "14") int days
  ) {
    return ApiResponse.success(moodService.getOverview(userId, days));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
    @RequestAttribute("userId") Long userId,
    @PathVariable Long id
  ) {
    moodService.deleteMood(userId, id);
    return ApiResponse.success(null);
  }
}
