package com.xinqing.ai.knowledge.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.knowledge.service.ArticleService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/knowledge/article")
public class ArticleController {

  private final ArticleService articleService;

  public ArticleController(ArticleService articleService) {
    this.articleService = articleService;
  }

  @GetMapping("/published")
  public ApiResponse<List<KnowledgeArticle>> published() {
    return ApiResponse.success(articleService.findPublished());
  }

  @GetMapping("/{id}")
  public ApiResponse<KnowledgeArticle> detail(@PathVariable Long id) {
    KnowledgeArticle article = articleService.findPublishedById(id);
    if (article == null) {
      return ApiResponse.failure(404, "文章不存在或已下线");
    }
    articleService.incrementViews(id);
    return ApiResponse.success(article);
  }

}
