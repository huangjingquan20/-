package com.xinqing.ai.knowledge.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.knowledge.service.ArticleService;
import com.xinqing.ai.security.RequiresAdmin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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

/** 知识文章管理：采用 @RequiresAdmin + 强类型 DTO 防越权赋值（Mass Assignment）与危险 URL。 */
@RequiresAdmin
@RestController
@RequestMapping("/api/admin/articles")
public class AdminArticleController {

  private final ArticleService articleService;

  public AdminArticleController(ArticleService articleService) {
    this.articleService = articleService;
  }

  public record ArticleCreateRequest(
    @NotBlank(message = "文章标题不能为空")
    @Size(max = 100, message = "文章标题不能超过 100 个字符")
    String title,
    @NotBlank(message = "文章分类不能为空")
    @Size(max = 50, message = "文章分类不能超过 50 个字符")
    String category,
    @Size(max = 500, message = "文章摘要不能超过 500 个字符")
    String summary,
    @NotBlank(message = "文章内容不能为空")
    @Size(max = 50000, message = "文章内容不能超过 50000 个字符")
    String content,
    @Size(max = 50, message = "作者名不能超过 50 个字符")
    String author,
    @Pattern(regexp = "^(|已发布|已下线)$", message = "文章状态仅支持「已发布」或「已下线」")
    String status,
    @Size(max = 500, message = "封面链接不能超过 500 个字符")
    @Pattern(regexp = "^(|https?://.*|/.*)$", message = "封面链接仅支持 http(s) 或站内相对路径")
    String cover,
    @Size(max = 500, message = "标签总长度不能超过 500 个字符")
    String tags
  ) {}

  public record ArticleUpdateRequest(
    @Size(max = 100, message = "文章标题不能超过 100 个字符")
    String title,
    @Size(max = 50, message = "文章分类不能超过 50 个字符")
    String category,
    @Size(max = 500, message = "文章摘要不能超过 500 个字符")
    String summary,
    @Size(max = 50000, message = "文章内容不能超过 50000 个字符")
    String content,
    @Size(max = 50, message = "作者名不能超过 50 个字符")
    String author,
    @Pattern(regexp = "^(|已发布|已下线)$", message = "文章状态仅支持「已发布」或「已下线」")
    String status,
    @Size(max = 500, message = "封面链接不能超过 500 个字符")
    @Pattern(regexp = "^(|https?://.*|/.*)$", message = "封面链接仅支持 http(s) 或站内相对路径")
    String cover,
    @Size(max = 500, message = "标签总长度不能超过 500 个字符")
    String tags
  ) {}

  @GetMapping
  public ApiResponse<List<KnowledgeArticle>> list(
    @RequestParam(required = false) String keyword,
    @RequestParam(required = false) String category,
    @RequestParam(required = false) String status
  ) {
    return ApiResponse.success(articleService.findAll(keyword, category, status));
  }

  @PostMapping
  public ApiResponse<KnowledgeArticle> create(@Valid @RequestBody ArticleCreateRequest request) {
    if (!articleService.categoryExists(request.category())) {
      return ApiResponse.failure(400, "文章分类不存在：" + request.category());
    }
    KnowledgeArticle article = new KnowledgeArticle();
    article.setTitle(request.title().trim());
    article.setCategory(request.category().trim());
    article.setSummary(request.summary());
    article.setContent(request.content());
    article.setAuthor(request.author());
    article.setStatus(request.status());
    article.setCover(request.cover());
    article.setTags(request.tags());
    return ApiResponse.success(articleService.create(article));
  }

  @PutMapping("/{id}")
  public ApiResponse<KnowledgeArticle> update(
    @PathVariable Long id,
    @Valid @RequestBody ArticleUpdateRequest request
  ) {
    if (request.category() != null && !request.category().isBlank() && !articleService.categoryExists(request.category())) {
      return ApiResponse.failure(400, "文章分类不存在：" + request.category());
    }
    KnowledgeArticle article = new KnowledgeArticle();
    article.setTitle(request.title() == null ? null : request.title().trim());
    article.setCategory(request.category() == null ? null : request.category().trim());
    article.setSummary(request.summary());
    article.setContent(request.content());
    article.setAuthor(request.author());
    article.setStatus(request.status() == null || request.status().isBlank() ? null : request.status());
    article.setCover(request.cover());
    article.setTags(request.tags());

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
}
