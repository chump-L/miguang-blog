package com.miguang.blog.service;

import com.miguang.blog.entity.Music;

import java.util.List;

/**
 * 音乐盒业务接口
 */
public interface MusicService {

    List<Music> listAll();

    Music getById(Integer id);

    int save(Music music);

    int update(Music music);

    int delete(Integer id);
}
