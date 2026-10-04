package com.xinqing.ai.knowledge.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.knowledge.service.ArticleService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 知识文章管理，挂在 /api/admin 下，由 TokenInterceptor 强制 ADMIN 角色。 */
@RestController
@RequestMapping("/api/admin/articles")
public class AdminArticleController {

  private final ArticleService articleService;

  public AdminArticleController(ArticleService articleService) {
    this.articleService = articleService;
  }

  @GetMapping
  public ApiResponse<List<KnowledgeArticle>> list(
    @RequestParam(required = false) String keyword,
    @RequestParam(required = false) String category,
    @RequestParam(required = false) String status
  ) {
    return ApiResponse.success(articleService.findAll(keyword, category, status));
  }

  @PostMapping
  public ApiResponse<KnowledgeArticle> create(@RequestBody KnowledgeArticle article) {
    String invalid = validate(article);
    if (invalid != null) {
      return ApiResponse.failure(400, invalid);
    }
    return ApiResponse.success(articleService.create(article));
  }

  @PutMapping("/{id}")
  public ApiResponse<KnowledgeArticle> update(
    @PathVariable Long id,
    @RequestBody KnowledgeArticle article
  ) {
    if (article.getCategory() != null && !articleService.categoryExists(article.getCategory())) {
      return ApiResponse.failure(400, "文章分类不存在：" + article.getCategory());
    }
    KnowledgeArticle updated = articleService.update(id, article);
    if (updated == null) {
      return ApiResponse.failure(404, "文章不存在");
    }
    return ApiResponse.success(updated);
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(@PathVariable Long id) {
    if (!articleService.delete(id)) {
      return ApiResponse.failure(404, "文章不存在");
    }
    return ApiResponse.success(null);
  }

  private String validate(KnowledgeArticle article) {
    if (article.getTitle() == null || article.getTitle().isBlank()) {
      return "文章标题不能为空";
    }
    if (article.getCategory() == null || article.getCategory().isBlank()) {
      return "文章分类不能为空";
    }
    if (!articleService.categoryExists(article.getCategory())) {
      return "文章分类不存在：" + article.getCategory();
    }
    if (article.getContent() == null || article.getContent().isBlank()) {
      return "文章内容不能为空";
    }
    return null;
  }
}
