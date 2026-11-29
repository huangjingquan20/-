package com.xinqing.ai.knowledge.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.CategoryNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

  @Mock
  private CategoryMapper categoryMapper;

  @InjectMocks
  private CategoryService categoryService;

  @Test
  void restoresSoftDeletedCategoryInsteadOfDuplicateInsert() {
    CategoryNode deleted = new CategoryNode();
    deleted.setId(9L);
    deleted.setParentId(0L);
    deleted.setName("睡眠调适");
    deleted.setSort(10);

    when(categoryMapper.countByName("睡眠调适")).thenReturn(0);
    when(categoryMapper.findDeletedByName("睡眠调适")).thenReturn(deleted);

    CategoryNode result = categoryService.create("睡眠调适", 30);

    assertEquals(9L, result.getId());
    assertEquals(30, result.getSort());
    verify(categoryMapper).restore(9L, 30);
    verify(categoryMapper, never()).insert(any());
  }

  @Test
  void blocksDeletingCategoryWithArticles() {
    CategoryNode existing = new CategoryNode();
    existing.setId(2L);
    existing.setName("情绪管理");

    when(categoryMapper.findById(2L)).thenReturn(existing);
    when(categoryMapper.countArticlesByCategoryName("情绪管理")).thenReturn(3);

    IllegalArgumentException ex = assertThrows(
      IllegalArgumentException.class,
      () -> categoryService.delete(2L)
    );
    assertTrue(ex.getMessage().contains("3 篇文章"));
    verify(categoryMapper, never()).softDelete(anyLong());
  }
}
