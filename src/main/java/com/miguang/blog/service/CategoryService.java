package com.miguang.blog.service;

import com.miguang.blog.entity.Category;

import java.util.List;

/**
 * 分类业务接口
 */
public interface CategoryService {

    List<Category> listAll();

    Category getById(Integer id);

    int save(Category category);

    int update(Category category);

    /** 分类下还有博客时不允许删除 */
    int delete(Integer id);
}
