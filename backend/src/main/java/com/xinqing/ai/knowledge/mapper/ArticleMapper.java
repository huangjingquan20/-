package com.xinqing.ai.knowledge.mapper;

import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ArticleMapper {

  @Select(
    """
    SELECT id, title, category, summary, content, author, views, status, cover, tags,
           created_at AS createdAt, updated_at AS updatedAt
    FROM knowledge_article
    WHERE status = '已发布'
    ORDER BY created_at DESC, id DESC
    """
  )
  List<KnowledgeArticle> findPublished();

  @Select(
    """
    <script>
    SELECT id, title, category, summary, content, author, views, status, cover, tags,
           created_at AS createdAt, updated_at AS updatedAt
    FROM knowledge_article
    <where>
      <if test="keyword != null and keyword != ''">
        AND title LIKE CONCAT('%', #{keyword}, '%') ESCAPE '\\'
      </if>
      <if test="category != null and category != ''">
        AND category = #{category}
      </if>
      <if test="status != null and status != ''">
        AND status = #{status}
      </if>
    </where>
    ORDER BY created_at DESC, id DESC
    </script>
    """
  )
  List<KnowledgeArticle> findAll(
    @Param("keyword") String keyword,
    @Param("category") String category,
    @Param("status") String status
  );

  @Select(
    """
    SELECT id, title, category, summary, content, author, views, status, cover, tags,
           created_at AS createdAt, updated_at AS updatedAt
    FROM knowledge_article
    WHERE id = #{id}
    LIMIT 1
    """
  )
  KnowledgeArticle findById(@Param("id") Long id);

  @Select(
    """
    SELECT id, title, category, summary, content, author, views, status, cover, tags,
           created_at AS createdAt, updated_at AS updatedAt
    FROM knowledge_article
    WHERE id = #{id} AND status = '已发布'
    LIMIT 1
    """
  )
  KnowledgeArticle findPublishedById(@Param("id") Long id);

  @Insert(
    """
    INSERT INTO knowledge_article (title, category, summary, content, author, status, cover, tags)
    VALUES (#{title}, #{category}, #{summary}, #{content}, #{author}, #{status}, #{cover}, #{tags})
    """
  )
  @Options(useGeneratedKeys = true, keyProperty = "id")
  void insert(KnowledgeArticle article);

  @Update(
    """
    <script>
    UPDATE knowledge_article
    <set>
      <if test="title != null">title = #{title},</if>
      <if test="category != null">category = #{category},</if>
      <if test="summary != null">summary = #{summary},</if>
      <if test="content != null">content = #{content},</if>
      <if test="author != null">author = #{author},</if>
      <if test="status != null">status = #{status},</if>
      <if test="cover != null">cover = #{cover},</if>
      <if test="tags != null">tags = #{tags},</if>
    </set>
    WHERE id = #{id}
    </script>
    """
  )
  int update(KnowledgeArticle article);

  @Update("UPDATE knowledge_article SET views = views + 1 WHERE id = #{id}")
  int incrementViews(@Param("id") Long id);

  @Delete("DELETE FROM knowledge_article WHERE id = #{id}")
  int deleteById(@Param("id") Long id);

  @Select(
    """
    <script>
    SELECT id, title, category, summary, content, author, views, status, cover, tags,
           created_at AS createdAt, updated_at AS updatedAt
    FROM knowledge_article
    WHERE status = '已发布'
      AND (
        <foreach collection="keywords" item="kw" separator=" OR ">
          title LIKE CONCAT('%', #{kw}, '%')
          OR tags LIKE CONCAT('%', #{kw}, '%')
        </foreach>
      )
    ORDER BY views DESC, created_at DESC
    LIMIT #{limit}
    </script>
    """
  )
  List<KnowledgeArticle> searchByKeywords(
    @Param("keywords") java.util.List<String> keywords,
    @Param("limit") int limit
  );
}