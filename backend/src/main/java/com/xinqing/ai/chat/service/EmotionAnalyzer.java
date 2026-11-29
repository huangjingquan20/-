package com.xinqing.ai.chat.service;

import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 轻量级实时情绪感知与危机守护分析器：
 * 零延迟识别用户消息中的情绪基调、呼吸放松建议信号与高风险危机词，
 * 供 SSE 实时驱动前端氛围光晕、呼吸仪引导及 24 小时援助守护卡片。
 */
@Component
public class EmotionAnalyzer {

  private static final Pattern CRISIS_PATTERN = Pattern.compile(
    "(不想活|活不下去|想死|自杀|轻生|结束生命|了结自己|割腕|跳楼|伤害自己|自残|离开这个世界|活着没意思|活着好累想解脱)"
  );

  // 排除明确否定或澄清语境，避免「我并没有想死」「我不会伤害自己」触发高危误报
  private static final Pattern CRISIS_NEGATION_PATTERN = Pattern.compile(
    "(没有|并不|并没有|不是|不会|不敢|不想|从未|从没|没打算|不会去|绝不会).{0,4}(自杀|轻生|想死|伤害自己|自残|结束生命|割腕|跳楼|了结自己)"
  );

  private static final Pattern INSOMNIA_PATTERN = Pattern.compile(
    "(失眠|睡不着|熬夜|半夜醒|凌晨|噩梦|入睡困难|闭上眼.*睡不着|通宵)"
  );

  private static final Pattern ANXIOUS_PATTERN = Pattern.compile(
    "(焦虑|心慌|紧张|害怕|恐惧|惊恐|喘不过气|发抖|坐立不安|胡思乱想|内耗|忐忑|惶恐|社恐)"
  );

  private static final Pattern STRESSED_PATTERN = Pattern.compile(
    "(压力|崩溃|窒息|加班|内卷|KPI|DDL|赶工|透支|倦怠|撑不住|好累|太累|疲惫|忙不过来|拖延)"
  );

  private static final Pattern SAD_PATTERN = Pattern.compile(
    "(难过|伤心|委屈|想哭|流泪|抑郁|低落|绝望|无助|痛苦|心痛|难受|失恋|分手|好丧|提不起劲|空虚)"
  );

  private static final Pattern LONELY_PATTERN = Pattern.compile(
    "(孤独|孤单|没人懂|没有人理解|不被理解|一个人|寂寞|被孤立|融不进去)"
  );

  private static final Pattern HAPPY_PATTERN = Pattern.compile(
    "(开心|高兴|快乐|好多了|轻松|晴朗|顺利|感谢|谢谢|治愈|释怀|振作|期待|幸福|满足)"
  );

  public record EmotionSignal(
    String code,
    String label,
    String aura,
    boolean breathSuggested,
    boolean crisis,
    String tip
  ) {}

  public EmotionSignal analyze(String text) {
    if (text == null || text.isBlank()) {
      return new EmotionSignal("calm", "林间平和", "calm", false, false, "慢慢说，我一直在听。");
    }
    String normalized = text.trim();
    boolean crisis =
      CRISIS_PATTERN.matcher(normalized).find() &&
      !CRISIS_NEGATION_PATTERN.matcher(normalized).find();

    if (crisis) {
      return new EmotionSignal(
        "crisis",
        "需要守护",
        "twilight",
        true,
        true,
        "你现在一定承受着非常沉重的痛苦，请不要独自面对，专业援助随时在你身边。"
      );
    }

    if (INSOMNIA_PATTERN.matcher(normalized).find()) {
      return new EmotionSignal(
        "insomnia",
        "深夜未眠",
        "night",
        true,
        false,
        "夜深了，大脑还没学会关机的话，要不要先做 1 分钟 4-7-8 助眠呼吸？"
      );
    }

    if (ANXIOUS_PATTERN.matcher(normalized).find()) {
      return new EmotionSignal(
        "anxious",
        "微风紧绷",
        "anxious",
        true,
        false,
        "察觉到你此刻有些紧绷，可以把肩膀轻轻放下来，一起做几次深呼吸。"
      );
    }

    if (STRESSED_PATTERN.matcher(normalized).find()) {
      return new EmotionSignal(
        "tired",
        "电量偏低",
        "stressed",
        true,
        false,
        "你已经扛了很久了，先允许自己在这里暂停一下，喘口气。"
      );
    }

    if (SAD_PATTERN.matcher(normalized).find()) {
      return new EmotionSignal(
        "rainy",
        "阵雨低落",
        "rainy",
        false,
        false,
        "难过的时候不需要急着好起来，你的每一份委屈都值得被温柔接住。"
      );
    }

    if (LONELY_PATTERN.matcher(normalized).find()) {
      return new EmotionSignal(
        "cloudy",
        "微凉孤单",
        "rainy",
        false,
        false,
        "此刻并不只有你一个人，心晴会安安静静地陪着你。"
      );
    }

    if (HAPPY_PATTERN.matcher(normalized).find()) {
      return new EmotionSignal(
        "sunny",
        "心晴朗朗",
        "sunny",
        false,
        false,
        "真为你感到开心，把这份小小的光亮好好珍藏下来吧。"
      );
    }

    return new EmotionSignal("calm", "温柔倾诉", "calm", false, false, "慢慢理清思绪，我随时都在。");
  }
}
