package com.miguang.blog.mapper;

import com.miguang.blog.entity.Photo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 照片墙数据访问
 */
@Mapper
public interface PhotoMapper {

    int insert(Photo photo);

    int update(Photo photo);

    int deleteById(@Param("id") Integer id);

    Photo selectById(@Param("id") Integer id);

    List<Photo> selectAll();

    int countAll();
}
