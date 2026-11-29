package com.xinqing.ai.chat.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AdminConversationServiceTest {

  @Test
  void neutralizesCsvFormulaInjection() {
    assertEquals("'=CMD|' /C calc'!A0", AdminConversationService.csvCell("=CMD|' /C calc'!A0"));
    assertEquals("'+1+1", AdminConversationService.csvCell("+1+1"));
    assertEquals("'-2+3", AdminConversationService.csvCell("-2+3"));
    assertEquals("'@SUM(1+1)", AdminConversationService.csvCell("@SUM(1+1)"));
  }

  @Test
  void quotesCommasAndQuotesWhileNeutralizing() {
    assertEquals("\"'=A1,B1\"", AdminConversationService.csvCell("=A1,B1"));
    assertEquals("\"hello \"\"world\"\"\"", AdminConversationService.csvCell("hello \"world\""));
    assertEquals("普通会话标题", AdminConversationService.csvCell("普通会话标题"));
  }
}
