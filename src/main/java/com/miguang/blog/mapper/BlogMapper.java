package com.miguang.blog.mapper;

import com.miguang.blog.entity.Blog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 博客数据访问
 */
@Mapper
public interface BlogMapper {

    int insert(Blog blog);

    int update(Blog blog);

    int deleteById(@Param("id") Integer id);

    Blog selectById(@Param("id") Integer id);

    /** 按自定义链接查已发布文章（/post/{slug}），查不到返回 null */
    Blog selectBySlug(@Param("slug") String slug);

    /** slug 唯一性校验：排除自身（excludeId 传 -1 表示新增场景） */
    int countBySlug(@Param("slug") String slug, @Param("excludeId") Integer excludeId);

    /**
     * 条件查询（关键字模糊 / 分类 / 标签 / 推荐 / 状态），配合 PageHelper 分页
     */
    List<Blog> selectList(Map<String, Object> params);

    /** 最近浏览 / 阅读排行 */
    List<Blog> selectHot(@Param("limit") int limit);

    /** 推荐位博客（首页轮播卡片） */
    List<Blog> selectRecommend(@Param("limit") int limit);

    /** 上一篇 / 下一篇 */
    Blog selectPrev(@Param("id") Integer id);

    Blog selectNext(@Param("id") Integer id);

    int increaseViews(@Param("id") Integer id);

    int increaseLike(@Param("id") Integer id);

    int countAll(@Param("published") Integer published);

    /** 全站总阅读量（页脚站点统计用） */
    long sumViews();

    int countByCategory(@Param("categoryId") Integer categoryId);

    /** 时间轴：全部已发布博客按时间倒序（只取需要的列） */
    List<Blog> selectTimeline();

    /** 全部已发布博客的标签串（标签云在 Service 层聚合，避免依赖各家数据库的日期/字符串函数差异） */
    List<String> selectAllTags();

    /** 最近发布的 N 篇（后台仪表盘用） */
    List<Blog> selectLatest(@Param("limit") int limit);

    /** 发布所有到期的定时文章，返回发布数量 */
    int publishDue();

    /** 清除定时发布时间（取消定时时调用，防止残留的过期时间被误发布） */
    int clearSchedule(@Param("id") Integer id);

    /** 移入回收站（软删除） */
    int softDelete(@Param("id") Integer id);

    /** 从回收站恢复 */
    int restore(@Param("id") Integer id);

    /** 全部已发布文章的发布时间（写作热力图在 Java 层按天聚合，避免各家数据库日期函数差异） */
    List<Date> selectPublishDates();

    /** 只更新访问密码列（文章密码明文 → BCrypt 懒迁移专用，不动其他字段） */
    int updatePassword(@Param("id") Integer id, @Param("password") String password);
}
