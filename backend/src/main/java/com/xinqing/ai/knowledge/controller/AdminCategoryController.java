package com.xinqing.ai.knowledge.controller;

import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.CategoryNode;
import com.xinqing.ai.knowledge.service.CategoryService;
import com.xinqing.ai.security.RequiresAdmin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理端知识分类 CRUD，@RequiresAdmin 与 /api/admin 前缀双重鉴权。 */
@RequiresAdmin
@RestController
@RequestMapping("/api/admin/categories")
public class AdminCategoryController {

  private final CategoryService categoryService;

  public AdminCategoryController(CategoryService categoryService) {
    this.categoryService = categoryService;
  }

  public record CategoryRequest(
    @NotBlank(message = "分类名称不能为空")
    @Size(max = 40, message = "分类名称不能超过 40 个字符")
    String name,
    @Min(value = 0, message = "排序值不能小于 0")
    @Max(value = 9999, message = "排序值不能大于 9999")
    Integer sort
  ) {}

  @GetMapping
  public ApiResponse<List<CategoryMapper.CategoryWithCount>> list() {
    return ApiResponse.success(categoryService.listAdminCategories());
  }

  @PostMapping
  public ApiResponse<CategoryNode> create(@Valid @RequestBody CategoryRequest request) {
    return ApiResponse.success(categoryService.create(request.name(), request.sort()));
  }

  @PutMapping("/{id}")
  public ApiResponse<Void> update(
    @PathVariable Long id,
    @Valid @RequestBody CategoryRequest request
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
