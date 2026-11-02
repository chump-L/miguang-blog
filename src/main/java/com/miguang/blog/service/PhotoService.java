package com.miguang.blog.service;

import com.miguang.blog.entity.Photo;

import java.util.List;

/**
 * 照片墙业务接口
 */
public interface PhotoService {

    List<Photo> listAll();

    Photo getById(Integer id);

    int save(Photo photo);

    int update(Photo photo);

    int delete(Integer id);

    int countAll();
}
