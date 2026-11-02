package com.miguang.blog.mapper;

import com.miguang.blog.entity.Category;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 分类数据访问
 */
@Mapper
public interface CategoryMapper {

    int insert(Category category);

    int update(Category category);

    int deleteById(@Param("id") Integer id);

    Category selectById(@Param("id") Integer id);

    /** 全部分类，附带每个分类下的博客数量 */
    List<Category> selectAll();

    /** 校验同名校验（新增/编辑时用） */
    int countByName(@Param("name") String name, @Param("excludeId") Integer excludeId);
}
