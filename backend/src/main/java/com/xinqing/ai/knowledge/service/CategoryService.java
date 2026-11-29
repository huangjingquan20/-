package com.xinqing.ai.knowledge.service;

import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.CategoryNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

  private final CategoryMapper categoryMapper;

  public CategoryService(CategoryMapper categoryMapper) {
    this.categoryMapper = categoryMapper;
  }

  public List<CategoryNode> findTree() {
    List<CategoryNode> all = categoryMapper.findAll();
    Map<Long, CategoryNode> nodes = new HashMap<>();
    all.forEach(node -> nodes.put(node.getId(), node));

    List<CategoryNode> roots = new ArrayList<>();
    for (CategoryNode node : all) {
      if (node.getParentId() == null || node.getParentId() == 0) {
        roots.add(node);
        continue;
      }
      CategoryNode parent = nodes.get(node.getParentId());
      if (parent == null) {
        roots.add(node);
      } else {
        parent.getChildren().add(node);
      }
    }
    return roots;
  }

  public List<CategoryMapper.CategoryWithCount> listAdminCategories() {
    return categoryMapper.findAllWithCount();
  }

  @Transactional
  public CategoryNode create(String rawName, Integer sort) {
    String name = rawName == null ? "" : rawName.trim();
    if (name.isEmpty()) {
      throw new IllegalArgumentException("分类名称不能为空");
    }
    if (name.length() > 40) {
      throw new IllegalArgumentException("分类名称不能超过 40 个字符");
    }
    if (categoryMapper.countByName(name) > 0) {
      throw new IllegalArgumentException("分类「" + name + "」已存在");
    }
    int finalSort = sort == null ? 50 : sort;
    // 若存在同名软删除记录，直接恢复复用，避免与 uk_category_parent_name 唯一索引冲突导致 500
    CategoryNode deleted = categoryMapper.findDeletedByName(name);
    if (deleted != null) {
      categoryMapper.restore(deleted.getId(), finalSort);
      deleted.setSort(finalSort);
      return deleted;
    }
    CategoryNode node = new CategoryNode();
    node.setParentId(0L);
    node.setName(name);
    node.setSort(finalSort);
    categoryMapper.insert(node);
    return node;
  }

  @Transactional
  public void update(Long id, String rawName, Integer sort) {
    CategoryNode existing = categoryMapper.findById(id);
    if (existing == null) {
      throw new IllegalArgumentException("分类不存在");
    }
    String name = rawName == null ? "" : rawName.trim();
    if (name.isEmpty()) {
      throw new IllegalArgumentException("分类名称不能为空");
    }
    if (name.length() > 40) {
      throw new IllegalArgumentException("分类名称不能超过 40 个字符");
    }
    if (categoryMapper.countByNameExcluding(name, id) > 0) {
      throw new IllegalArgumentException("分类「" + name + "」已存在");
    }
    int finalSort = sort == null ? (existing.getSort() == null ? 0 : existing.getSort()) : sort;
    categoryMapper.update(id, name, finalSort);
    if (!existing.getName().equals(name)) {
      categoryMapper.renameArticlesCategory(existing.getName(), name);
    }
  }

  @Transactional
  public void delete(Long id) {
    CategoryNode existing = categoryMapper.findById(id);
    if (existing == null) {
      throw new IllegalArgumentException("分类不存在");
    }
    int articleCount = categoryMapper.countArticlesByCategoryName(existing.getName());
    if (articleCount > 0) {
      throw new IllegalArgumentException(
        "分类「" + existing.getName() + "」下还有 " + articleCount + " 篇文章，请先调整文章分类后再删除"
      );
    }
    categoryMapper.softDelete(id);
  }
}
