package com.miguang.blog.mapper;

import com.miguang.blog.entity.Music;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 音乐盒数据访问
 */
@Mapper
public interface MusicMapper {

    int insert(Music music);

    int update(Music music);

    int deleteById(@Param("id") Integer id);

    Music selectById(@Param("id") Integer id);

    List<Music> selectAll();
}
