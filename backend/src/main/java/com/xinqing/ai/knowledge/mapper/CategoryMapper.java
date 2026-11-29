package com.xinqing.ai.knowledge.mapper;

import com.xinqing.ai.knowledge.model.CategoryNode;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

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

  @Select(
    """
    SELECT c.id,
           c.parent_id AS parentId,
           c.name,
           c.sort,
           (SELECT COUNT(*) FROM knowledge_article a WHERE a.category = c.name) AS articleCount
    FROM knowledge_category c
    WHERE c.deleted = 0
    ORDER BY c.sort ASC, c.id ASC
    """
  )
  List<CategoryWithCount> findAllWithCount();

  @Select(
    """
    SELECT id, parent_id AS parentId, name, sort
    FROM knowledge_category
    WHERE id = #{id} AND deleted = 0
    LIMIT 1
    """
  )
  CategoryNode findById(@Param("id") Long id);

  @Select("SELECT COUNT(*) FROM knowledge_category WHERE deleted = 0 AND name = #{name}")
  int countByName(@Param("name") String name);

  @Select(
    """
    SELECT id, parent_id AS parentId, name, sort
    FROM knowledge_category
    WHERE deleted = 1 AND parent_id = 0 AND name = #{name}
    LIMIT 1
    """
  )
  CategoryNode findDeletedByName(@Param("name") String name);

  @Update(
    """
    UPDATE knowledge_category
    SET deleted = 0, sort = #{sort}
    WHERE id = #{id}
    """
  )
  int restore(@Param("id") Long id, @Param("sort") int sort);

  @Select(
    "SELECT COUNT(*) FROM knowledge_category WHERE deleted = 0 AND name = #{name} AND id <> #{excludeId}"
  )
  int countByNameExcluding(@Param("name") String name, @Param("excludeId") Long excludeId);

  @Select("SELECT COUNT(*) FROM knowledge_article WHERE category = #{categoryName}")
  int countArticlesByCategoryName(@Param("categoryName") String categoryName);

  @Insert(
    """
    INSERT INTO knowledge_category (parent_id, name, sort, deleted)
    VALUES (#{parentId}, #{name}, #{sort}, 0)
    """
  )
  @Options(useGeneratedKeys = true, keyProperty = "id")
  void insert(CategoryNode node);

  @Update(
    """
    UPDATE knowledge_category
    SET name = #{name}, sort = #{sort}
    WHERE id = #{id} AND deleted = 0
    """
  )
  int update(@Param("id") Long id, @Param("name") String name, @Param("sort") int sort);

  @Update("UPDATE knowledge_article SET category = #{newName} WHERE category = #{oldName}")
  int renameArticlesCategory(@Param("oldName") String oldName, @Param("newName") String newName);

  @Update("UPDATE knowledge_category SET deleted = 1 WHERE id = #{id} AND deleted = 0")
  int softDelete(@Param("id") Long id);

  class CategoryWithCount {

    private Long id;
    private Long parentId;
    private String name;
    private Integer sort;
    private int articleCount;

    public Long getId() {
      return id;
    }

    public void setId(Long id) {
      this.id = id;
    }

    public Long getParentId() {
      return parentId;
    }

    public void setParentId(Long parentId) {
      this.parentId = parentId;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public Integer getSort() {
      return sort;
    }

    public void setSort(Integer sort) {
      this.sort = sort;
    }

    public int getArticleCount() {
      return articleCount;
    }

    public void setArticleCount(int articleCount) {
      this.articleCount = articleCount;
    }
  }
}
