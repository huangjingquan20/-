package com.xinqing.ai.knowledge.service;

import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.CategoryNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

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
}
