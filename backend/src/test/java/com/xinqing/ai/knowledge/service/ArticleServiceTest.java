package com.xinqing.ai.knowledge.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.xinqing.ai.knowledge.mapper.ArticleMapper;
import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ArticleServiceTest {

  private ArticleMapper articleMapper;
  private CategoryMapper categoryMapper;
  private ArticleService articleService;

  @BeforeEach
  void setUp() {
    articleMapper = mock(ArticleMapper.class);
    categoryMapper = mock(CategoryMapper.class);
    articleService = new ArticleService(articleMapper, categoryMapper);

    List<KnowledgeArticle> mockArticles = List.of(
      createArticle(1L, "认识你的情绪：情绪不是敌人，而是信使", "心理健康基础", "情绪管理,心理健康,自我觉察", 100),
      createArticle(2L, "深度呼吸：三分钟找回内心的平静", "情绪管理", "呼吸练习,情绪调节,放松技巧", 85),
      createArticle(3L, "社交焦虑不是性格缺陷", "人际关系", "社交焦虑,人际关系,自信心", 90),
      createArticle(4L, "职场倦怠：不只是累了那么简单", "压力缓解", "职业倦怠,工作压力,职场心理", 120),
      createArticle(5L, "如何建立健康的心理边界", "人际关系", "心理边界,人际关系,自我关爱", 75),
      createArticle(6L, "正念冥想入门：每天五分钟，重新连接当下", "情绪管理", "正念冥想,情绪管理,放松练习", 95),
      createArticle(7L, "失眠的心理调适：让大脑学会「关机」", "心理健康基础", "失眠,睡眠健康,心理调适", 150),
      createArticle(8L, "拖延不是懒，而是情绪调节问题", "压力缓解", "拖延,情绪调节,自我管理", 110),
      createArticle(9L, "共情疲劳：当关心别人变成一种负担", "人际关系", "共情疲劳,人际关系,自我关爱", 60),
      createArticle(10L, "自我关怀：像对待好朋友一样对待自己", "心理健康基础", "自我关怀,心理健康,自我接纳", 80)
    );

    when(articleMapper.findPublished()).thenReturn(mockArticles);
  }

  private KnowledgeArticle createArticle(Long id, String title, String category, String tags, int views) {
    KnowledgeArticle article = new KnowledgeArticle();
    article.setId(id);
    article.setTitle(title);
    article.setCategory(category);
    article.setTags(tags);
    article.setSummary(title + " 摘要");
    article.setViews(views);
    article.setStatus("已发布");
    return article;
  }

  @Test
  void testMatchSleepAndAnxiety() {
    List<KnowledgeArticle> results = articleService.matchByMessage("我最近工作压力很大，天天失眠睡不着，而且很焦虑，怎么办？", 3);
    assertFalse(results.isEmpty());
    // 应该命中失眠或职场倦怠等文章
    boolean containsSleepOrWork = results.stream().anyMatch(a -> a.getId() == 7L || a.getId() == 4L);
    assertTrue(containsSleepOrWork, "应当成功匹配失眠或职场压力文章");
  }

  @Test
  void testMatchProcrastination() {
    List<KnowledgeArticle> results = articleService.matchByMessage("我总是拖延，不想动，没动力做事情", 3);
    assertFalse(results.isEmpty());
    assertEquals(8L, results.get(0).getId(), "拖延相关问题首推拖延调适文章");
  }

  @Test
  void testMatchSocialAnxiety() {
    List<KnowledgeArticle> results = articleService.matchByMessage("去人多的地方或者和别人交流总觉得社恐紧张害怕", 3);
    assertFalse(results.isEmpty());
    boolean containsSocial = results.stream().anyMatch(a -> a.getId() == 3L || a.getId() == 5L);
    assertTrue(containsSocial, "社交恐惧应当命中社交焦虑或人际边界文章");
  }

  @Test
  void testMatchBreathingRelaxation() {
    List<KnowledgeArticle> results = articleService.matchByMessage("我怎么做深呼吸放松练习？", 3);
    assertFalse(results.isEmpty());
    assertEquals(2L, results.get(0).getId(), "呼吸放松首推深度呼吸文章");
  }

  @Test
  void testMatchSelfCriticism() {
    List<KnowledgeArticle> results = articleService.matchByMessage("我总是自责讨厌自己，觉得自己一无是处", 3);
    assertFalse(results.isEmpty());
    assertEquals(10L, results.get(0).getId(), "自责讨厌自己首推自我关怀文章");
  }
}
