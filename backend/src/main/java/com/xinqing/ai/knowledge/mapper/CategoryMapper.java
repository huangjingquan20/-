package com.xinqing.ai.knowledge.mapper;

import com.xinqing.ai.knowledge.model.CategoryNode;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CategoryMapper {
  @Select(
    """
    SELECT id, parent_id AS parentId, name, sort
    FROM knowledge_category
    WHERE deleted = 0
    ORDER BY sort ASC, id ASC
    """
  )
  List<CategoryNode> findAll();

  @Select("SELECT COUNT(*) FROM knowledge_category WHERE deleted = 0 AND name = #{name}")
  int countByName(@Param("name") String name);
}
