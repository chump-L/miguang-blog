package com.miguang.blog.service;

import com.miguang.blog.common.PageResult;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.vo.ArchiveVo;
import com.miguang.blog.vo.TagVo;

import java.util.List;
import java.util.Map;

/**
 * 博客业务接口
 */
public interface BlogService {

    /** 分页 + 多条件查询（前台首页 / 分类页 / 标签页共用） */
    PageResult<Blog> page(int pageNum, int pageSize, String keyword, Integer categoryId, String tag,
                          Integer recommend, Integer published, String orderBy);

    /** 同上，includeDeleted：null/0=排除回收站（默认），1=只看回收站 */
    PageResult<Blog> page(int pageNum, int pageSize, String keyword, Integer categoryId, String tag,
                          Integer recommend, Integer published, String orderBy, Integer includeDeleted);

    /** 不分页的条件查询（后台导出、归档用） */
    List<Blog> listAll(Integer published);

    Blog getById(Integer id);

    /** 按自定义链接查已发布文章，查不到抛 404 */
    Blog getBySlug(String slug);

    /** 打开详情页：阅读量 +1，并返回博客 */
    Blog open(Integer id);

    int save(Blog blog);

    int update(Blog blog);

    /** 删除博客，同时清理其评论 */
    int delete(Integer id);

    /** 移入回收站（软删除，前台不可见，可恢复） */
    int moveToRecycle(Integer id);

    /** 从回收站恢复 */
    int restoreFromRecycle(Integer id);

    List<Blog> recommend(int limit);

    List<Blog> hot(int limit);

    int like(Integer id);

    Blog prev(Integer id);

    Blog next(Integer id);

    /** 后台仪表盘统计：博客数 / 分类数 / 评论数 / 浏览总量等 */
    Map<String, Object> dashboard();

    /** 时间轴归档：按年月分组 */
    List<ArchiveVo> archive();

    /** 标签云 */
    List<TagVo> tagCloud();

    /**
     * 写作热力图数据：yyyy-MM-dd → 当天发布文章数（近一年，key 只含有文章的日期）
     */
    Map<String, Integer> heatmap();

    /** 发布所有到期的定时文章，返回发布数量 */
    int publishDue();

    /** 清除定时发布时间 */
    void clearSchedule(Integer id);

    /** 只更新访问密码（BCrypt 懒迁移专用） */
    void updatePassword(Integer id, String password);
}
