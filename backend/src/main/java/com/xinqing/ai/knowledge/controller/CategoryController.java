package com.xinqing.ai.knowledge.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.knowledge.model.CategoryNode;
import com.xinqing.ai.knowledge.service.CategoryService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/knowledge/category")
public class CategoryController {

  private final CategoryService categoryService;

  public CategoryController(CategoryService categoryService) {
    this.categoryService = categoryService;
  }

  @GetMapping("/tree")
  public ApiResponse<List<CategoryNode>> tree() {
    return ApiResponse.success(categoryService.findTree());
  }
}
