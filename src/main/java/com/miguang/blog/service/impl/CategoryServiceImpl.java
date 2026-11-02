package com.miguang.blog.service.impl;

import com.miguang.blog.common.BlogException;
import com.miguang.blog.config.CacheConfig;
import com.miguang.blog.entity.Category;
import com.miguang.blog.mapper.BlogMapper;
import com.miguang.blog.mapper.CategoryMapper;
import com.miguang.blog.service.CategoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

/**
 * 分类业务实现
 */
@Service
public class CategoryServiceImpl implements CategoryService {

    private static final Logger log = LoggerFactory.getLogger(CategoryServiceImpl.class);

    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private BlogMapper blogMapper;

    @Override
    @Cacheable(cacheNames = CacheConfig.CATEGORIES)
    public List<Category> listAll() {
        return categoryMapper.selectAll();
    }

    @Override
    public Category getById(Integer id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BlogException(404, "分类不存在");
        }
        return category;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = CacheConfig.CATEGORIES, allEntries = true)
    public int save(Category category) {
        validate(category, null);
        category.setCreateTime(new Date());
        if (category.getSortOrder() == null) {
            category.setSortOrder(0);
        }
        return categoryMapper.insert(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = CacheConfig.CATEGORIES, allEntries = true)
    public int update(Category category) {
        if (category.getId() == null) {
            throw new BlogException("缺少分类 id");
        }
        validate(category, category.getId());
        return categoryMapper.update(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = CacheConfig.CATEGORIES, allEntries = true)
    public int delete(Integer id) {
        int used = blogMapper.countByCategory(id);
        if (used > 0) {
            throw new BlogException("该分类下还有 " + used + " 篇博客，请先转移或删除后再删分类");
        }
        log.info("删除分类 id={}", id);
        return categoryMapper.deleteById(id);
    }

    private void validate(Category category, Integer excludeId) {
        if (category.getName() == null || category.getName().trim().isEmpty()) {
            throw new BlogException("分类名称不能为空");
        }
        if (categoryMapper.countByName(category.getName().trim(), excludeId) > 0) {
            throw new BlogException("分类「" + category.getName() + "」已存在");
        }
        category.setName(category.getName().trim());
    }
}
