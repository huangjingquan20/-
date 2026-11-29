package com.xinqing.ai.knowledge.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.CategoryNode;
import com.xinqing.ai.knowledge.service.CategoryService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理端知识分类 CRUD，挂在 /api/admin 下由 TokenInterceptor 强制 ADMIN 角色。 */
@RestController
@RequestMapping("/api/admin/categories")
public class AdminCategoryController {

  private final CategoryService categoryService;

  public AdminCategoryController(CategoryService categoryService) {
    this.categoryService = categoryService;
  }

  public record CategoryRequest(String name, Integer sort) {}

  @GetMapping
  public ApiResponse<List<CategoryMapper.CategoryWithCount>> list() {
    return ApiResponse.success(categoryService.listAdminCategories());
  }

  @PostMapping
  public ApiResponse<CategoryNode> create(@RequestBody CategoryRequest request) {
    return ApiResponse.success(categoryService.create(request.name(), request.sort()));
  }

  @PutMapping("/{id}")
  public ApiResponse<Void> update(
    @PathVariable Long id,
    @RequestBody CategoryRequest request
  ) {
    categoryService.update(id, request.name(), request.sort());
    return ApiResponse.success(null);
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(@PathVariable Long id) {
    categoryService.delete(id);
    return ApiResponse.success(null);
  }
}
