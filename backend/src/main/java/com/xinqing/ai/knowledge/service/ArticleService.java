package com.xinqing.ai.knowledge.service;

import com.xinqing.ai.knowledge.mapper.ArticleMapper;
import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ArticleService {

  private final ArticleMapper articleMapper;
  private final CategoryMapper categoryMapper;

  public ArticleService(ArticleMapper articleMapper, CategoryMapper categoryMapper) {
    this.articleMapper = articleMapper;
    this.categoryMapper = categoryMapper;
  }

  /** 分类必须来自 knowledge_category 表，避免写进拼错的自定义分类。 */
  public boolean categoryExists(String name) {
    return name != null && !name.isBlank() && categoryMapper.countByName(name.trim()) > 0;
  }

  public List<KnowledgeArticle> findPublished() {
    return articleMapper.findPublished();
  }

  public List<KnowledgeArticle> findAll(String keyword, String category, String status) {
    return articleMapper.findAll(keyword, category, status);
  }

  public KnowledgeArticle findById(Long id) {
    return articleMapper.findById(id);
  }

  public KnowledgeArticle create(KnowledgeArticle article) {
    if (article.getAuthor() == null || article.getAuthor().isBlank()) {
      article.setAuthor("系统管理员");
    }
    if (article.getStatus() == null || article.getStatus().isBlank()) {
      article.setStatus("已发布");
    }
    articleMapper.insert(article);
    return article;
  }

  public KnowledgeArticle update(Long id, KnowledgeArticle article) {
    KnowledgeArticle existing = articleMapper.findById(id);
    if (existing == null) {
      return null;
    }
    article.setId(id);
    articleMapper.update(article);
    return articleMapper.findById(id);
  }

  public boolean delete(Long id) {
    return articleMapper.deleteById(id) > 0;
  }

  public void incrementViews(Long id) {
    articleMapper.incrementViews(id);
  }
}
