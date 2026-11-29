package com.xinqing.ai.chat.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class EmotionAnalyzerTest {

  private final EmotionAnalyzer analyzer = new EmotionAnalyzer();

  @Test
  void detectsCrisisSignal() {
    var signal = analyzer.analyze("我觉得活着没意思，甚至有点不想活了");
    assertTrue(signal.crisis());
    assertTrue(signal.breathSuggested());
    assertEquals("crisis", signal.code());
  }

  @Test
  void ignoresNegatedCrisisExpression() {
    var signal = analyzer.analyze("我虽然很累，但我并没有想死，也绝不会伤害自己");
    assertFalse(signal.crisis());
    assertNotEquals("crisis", signal.code());
  }

  @Test
  void detectsInsomniaAndSuggestsBreathing() {
    var signal = analyzer.analyze("昨晚又失眠睡不着，凌晨三点还在睁眼");
    assertFalse(signal.crisis());
    assertTrue(signal.breathSuggested());
    assertEquals("insomnia", signal.code());
    assertEquals("night", signal.aura());
  }

  @Test
  void detectsAnxiety() {
    var signal = analyzer.analyze("明天汇报好焦虑，感觉心慌坐立不安");
    assertFalse(signal.crisis());
    assertTrue(signal.breathSuggested());
    assertEquals("anxious", signal.code());
  }

  @Test
  void detectsSunnyMood() {
    var signal = analyzer.analyze("今天一切都很顺利，觉得好轻松好开心");
    assertFalse(signal.crisis());
    assertFalse(signal.breathSuggested());
    assertEquals("sunny", signal.code());
  }
}
