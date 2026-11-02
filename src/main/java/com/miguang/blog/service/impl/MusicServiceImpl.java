package com.miguang.blog.service.impl;

import com.miguang.blog.common.BlogException;
import com.miguang.blog.entity.Music;
import com.miguang.blog.mapper.MusicMapper;
import com.miguang.blog.service.MusicService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 音乐盒业务实现
 */
@Service
public class MusicServiceImpl implements MusicService {

    @Autowired
    private MusicMapper musicMapper;

    @Override
    public List<Music> listAll() {
        return musicMapper.selectAll();
    }

    @Override
    public Music getById(Integer id) {
        Music music = musicMapper.selectById(id);
        if (music == null) {
            throw new BlogException(404, "曲目不存在");
        }
        return music;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int save(Music music) {
        if (music.getTitle() == null || music.getTitle().trim().isEmpty()) {
            throw new BlogException("曲名不能为空");
        }
        if (music.getSortOrder() == null) {
            music.setSortOrder(0);
        }
        return musicMapper.insert(music);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int update(Music music) {
        if (music.getId() == null) {
            throw new BlogException("缺少曲目 id");
        }
        return musicMapper.update(music);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(Integer id) {
        return musicMapper.deleteById(id);
    }
}
