package com.xinqing.ai.mood.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateMoodRequest(
  @NotBlank(message = "请选择情绪状态")
  @Size(max = 32, message = "情绪编码过长")
  String moodCode,

  @Size(max = 32, message = "情绪名称过长")
  String moodLabel,

  @Min(value = 1, message = "情绪强度最低为 1")
  @Max(value = 5, message = "情绪强度最高为 5")
  Integer intensity,

  @Size(max = 255, message = "情绪标签过长")
  String tags,

  @Size(max = 500, message = "心情随笔最多 500 字")
  String note
) {}
