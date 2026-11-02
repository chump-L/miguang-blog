package com.miguang.blog.service.impl;

import com.miguang.blog.common.BlogException;
import com.miguang.blog.entity.Photo;
import com.miguang.blog.mapper.PhotoMapper;
import com.miguang.blog.service.PhotoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

/**
 * 照片墙业务实现
 */
@Service
public class PhotoServiceImpl implements PhotoService {

    @Autowired
    private PhotoMapper photoMapper;

    @Override
    public List<Photo> listAll() {
        return photoMapper.selectAll();
    }

    @Override
    public Photo getById(Integer id) {
        Photo photo = photoMapper.selectById(id);
        if (photo == null) {
            throw new BlogException(404, "照片不存在");
        }
        return photo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int save(Photo photo) {
        if (photo.getUrl() == null || photo.getUrl().trim().isEmpty()) {
            throw new BlogException("图片地址不能为空");
        }
        if (photo.getSortOrder() == null) {
            photo.setSortOrder(0);
        }
        photo.setCreateTime(new Date());
        return photoMapper.insert(photo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int update(Photo photo) {
        if (photo.getId() == null) {
            throw new BlogException("缺少照片 id");
        }
        return photoMapper.update(photo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(Integer id) {
        return photoMapper.deleteById(id);
    }

    @Override
    public int countAll() {
        return photoMapper.countAll();
    }
}
