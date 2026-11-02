package com.miguang.blog.service.impl;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.miguang.blog.common.BlogException;
import com.miguang.blog.common.PageResult;
import com.miguang.blog.common.Utils;
import com.miguang.blog.config.CacheConfig;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.mapper.BlogMapper;
import com.miguang.blog.mapper.CategoryMapper;
import com.miguang.blog.mapper.CommentMapper;
import com.miguang.blog.mapper.MessageMapper;
import com.miguang.blog.mapper.PhotoMapper;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.vo.ArchiveVo;
import com.miguang.blog.vo.TagVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 博客业务实现
 */
@Service
public class BlogServiceImpl implements BlogService {

    private static final Logger log = LoggerFactory.getLogger(BlogServiceImpl.class);

    @Autowired
    private BlogMapper blogMapper;
    @Autowired
    private CommentMapper commentMapper;
    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private MessageMapper messageMapper;
    @Autowired
    private PhotoMapper photoMapper;

    @Override
    public PageResult<Blog> page(int pageNum, int pageSize, String keyword, Integer categoryId, String tag,
                                 Integer recommend, Integer published, String orderBy) {
        return page(pageNum, pageSize, keyword, categoryId, tag, recommend, published, orderBy, null);
    }

    @Override
    public PageResult<Blog> page(int pageNum, int pageSize, String keyword, Integer categoryId, String tag,
                                 Integer recommend, Integer published, String orderBy, Integer includeDeleted) {
        Map<String, Object> params = new HashMap<>();
        params.put("includeDeleted", includeDeleted);
        params.put("keyword", keyword);
        params.put("categoryId", categoryId);
        params.put("tag", tag);
        params.put("recommend", recommend);
        params.put("published", published);
        params.put("orderBy", orderBy);

        PageHelper.startPage(pageNum, pageSize);
        List<Blog> list = blogMapper.selectList(params);
        PageInfo<Blog> info = new PageInfo<>(list);
        return new PageResult<>(info.getList(), info.getTotal(), info.getPageNum(), info.getPageSize());
    }

    @Override
    public List<Blog> listAll(Integer published) {
        Map<String, Object> params = new HashMap<>();
        params.put("published", published);
        return blogMapper.selectList(params);
    }

    @Override
    public Blog getById(Integer id) {
        Blog blog = blogMapper.selectById(id);
        if (blog == null) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        return blog;
    }

    @Override
    public Blog getBySlug(String slug) {
        if (slug == null || slug.trim().isEmpty()) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        Blog blog = blogMapper.selectBySlug(slug.trim());
        if (blog == null) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        return blog;
    }

    @Override
    public Blog open(Integer id) {
        blogMapper.increaseViews(id);
        Blog blog = blogMapper.selectById(id);
        if (blog == null) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        return blog;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = {CacheConfig.HOT, CacheConfig.RECOMMEND, CacheConfig.TAG_CLOUD}, allEntries = true)
    public int save(Blog blog) {
        if (blog.getTitle() == null || blog.getTitle().trim().isEmpty()) {
            throw new BlogException("标题不能为空");
        }
        Date now = new Date();
        blog.setCreateTime(now);
        blog.setUpdateTime(now);
        blog.setSlug(normalizeSlug(blog.getSlug(), null));
        if (blog.getViews() == null) {
            blog.setViews(0);
        }
        if (blog.getLikeCount() == null) {
            blog.setLikeCount(0);
        }
        if (blog.getRecommend() == null) {
            blog.setRecommend(0);
        }
        if (blog.getPublished() == null) {
            blog.setPublished(1);
        }
        // 正文先消毒，再谈摘要和封面（借鉴 mblog StringEscapeEditor：入库前清掉脚本注入向量）
        blog.setContent(Utils.sanitizeRichText(blog.getContent()));
        // 摘要留空时自动从正文生成
        if (blog.getSummary() == null || blog.getSummary().trim().isEmpty()) {
            blog.setSummary(Utils.autoSummary(blog.getContent(), 120));
        }
        // 封面留空时自动取正文第一张图（借鉴 mblog PreviewTextUtils.extractImage）
        if (blog.getCover() == null || blog.getCover().trim().isEmpty()) {
            blog.setCover(Utils.extractFirstImage(blog.getContent()));
        }
        int rows = blogMapper.insert(blog);
        log.info("新增博客成功：id={}, title={}", blog.getId(), blog.getTitle());
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = {CacheConfig.HOT, CacheConfig.RECOMMEND, CacheConfig.TAG_CLOUD}, allEntries = true)
    public int update(Blog blog) {
        if (blog.getId() == null) {
            throw new BlogException("缺少博客 id");
        }
        blog.setUpdateTime(new Date());
        blog.setSlug(normalizeSlug(blog.getSlug(), blog.getId()));
        // 同新增：先消毒再落库
        blog.setContent(Utils.sanitizeRichText(blog.getContent()));
        if (blog.getSummary() == null || blog.getSummary().trim().isEmpty()) {
            blog.setSummary(Utils.autoSummary(blog.getContent(), 120));
        }
        if (blog.getCover() == null || blog.getCover().trim().isEmpty()) {
            blog.setCover(Utils.extractFirstImage(blog.getContent()));
        }
        int rows = blogMapper.update(blog);
        log.info("更新博客成功：id={}", blog.getId());
        return rows;
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.HOT, CacheConfig.RECOMMEND, CacheConfig.TAG_CLOUD}, allEntries = true)
    public int moveToRecycle(Integer id) {
        return blogMapper.softDelete(id);
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.HOT, CacheConfig.RECOMMEND, CacheConfig.TAG_CLOUD}, allEntries = true)
    public int restoreFromRecycle(Integer id) {
        return blogMapper.restore(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(Integer id) {
        int c = commentMapper.deleteByBlogId(id);
        int rows = blogMapper.deleteById(id);
        log.info("彻底删除博客 id={}，级联删除评论 {} 条", id, c);
        return rows;
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.RECOMMEND, key = "#limit")
    public List<Blog> recommend(int limit) {
        return blogMapper.selectRecommend(limit);
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.HOT, key = "#limit")
    public List<Blog> hot(int limit) {
        return blogMapper.selectHot(limit);
    }

    @Override
    public int like(Integer id) {
        blogMapper.increaseLike(id);
        return 1;
    }

    @Override
    public Blog prev(Integer id) {
        return blogMapper.selectPrev(id);
    }

    @Override
    public Blog next(Integer id) {
        return blogMapper.selectNext(id);
    }

    @Override
    public Map<String, Object> dashboard() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("blogTotal", blogMapper.countAll(null));
        map.put("blogPublished", blogMapper.countAll(1));
        map.put("blogDraft", blogMapper.countAll(0));
        map.put("categoryTotal", categoryMapper.selectAll().size());
        map.put("commentTotal", commentMapper.countAll());
        map.put("messageTotal", messageMapper.countAll());
        map.put("photoTotal", photoMapper.countAll());

        int views = 0;
        int likes = 0;
        for (Blog b : blogMapper.selectTimeline()) {
            views += b.getViews() == null ? 0 : b.getViews();
            likes += b.getLikeCount() == null ? 0 : b.getLikeCount();
        }
        map.put("viewTotal", views);
        map.put("likeTotal", likes);
        map.put("hotList", blogMapper.selectHot(5));
        map.put("latestList", blogMapper.selectLatest(5));
        map.put("recentComments", commentMapper.selectRecent(6));
        map.put("categoryStats", categoryMapper.selectAll());
        return map;
    }

    @Override
    public List<ArchiveVo> archive() {
        List<Blog> all = blogMapper.selectTimeline();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM");
        // LinkedHashMap 保证月份顺序（SQL 已按时间倒序）
        Map<String, ArchiveVo> bucket = new LinkedHashMap<>();
        for (Blog b : all) {
            Date t = b.getCreateTime() == null ? new Date() : b.getCreateTime();
            String month = fmt.format(t);
            ArchiveVo vo = bucket.get(month);
            if (vo == null) {
                vo = new ArchiveVo(month);
                bucket.put(month, vo);
            }
            vo.addBlog(b);
        }
        return new ArrayList<>(bucket.values());
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.TAG_CLOUD)
    public List<TagVo> tagCloud() {
        List<String> tagStrings = blogMapper.selectAllTags();
        Map<String, Integer> counter = new HashMap<>();
        for (String s : tagStrings) {
            if (s == null) {
                continue;
            }
            for (String t : s.split(",")) {
                String tag = t.trim();
                if (!tag.isEmpty()) {
                    counter.put(tag, counter.getOrDefault(tag, 0) + 1);
                }
            }
        }
        List<TagVo> list = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counter.entrySet()) {
            list.add(new TagVo(e.getKey(), e.getValue()));
        }
        // 出现次数多的排前面
        Collections.sort(list, new Comparator<TagVo>() {
            @Override
            public int compare(TagVo a, TagVo b) {
                return b.getCount() - a.getCount();
            }
        });
        return list;
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.TAG_CLOUD, key = "'heatmap'")
    public Map<String, Integer> heatmap() {
        List<Date> dates = blogMapper.selectPublishDates();
        SimpleDateFormat dayFmt = new SimpleDateFormat("yyyy-MM-dd");
        SimpleDateFormat yearFmt = new SimpleDateFormat("yyyy");
        String thisYear = yearFmt.format(new Date());
        Map<String, Integer> map = new HashMap<>();
        for (Date d : dates) {
            if (d == null) {
                continue;
            }
            // 老文章的 create_time 年份可能久远，热力图只统计今年
            if (!thisYear.equals(yearFmt.format(d))) {
                continue;
            }
            String day = dayFmt.format(d);
            map.put(day, map.containsKey(day) ? map.get(day) + 1 : 1);
        }
        return map;
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.HOT, CacheConfig.RECOMMEND, CacheConfig.TAG_CLOUD}, allEntries = true)
    public int publishDue() {
        int rows = blogMapper.publishDue();
        if (rows > 0) {
            log.info("定时发布完成：{} 篇文章到点上线", rows);
        }
        return rows;
    }

    @Override
    public void clearSchedule(Integer id) {
        if (id != null) {
            blogMapper.clearSchedule(id);
        }
    }

    /**
     * 规范化自定义链接：
     * 空 -> null（走默认 /blog/{id}）；只允许小写字母、数字、连字符，最长 100；
     * 唯一性在 Service 层校验（老库迁移只加列不加索引，靠这里兜底）。
     * 注意：更新时传空串不会清掉已有 slug（内部局部更新也走 update，
     * 用 null 区分"没提交"与"清空"，这里选择从简 —— 想换 slug 直接填新的）。
     */
    private String normalizeSlug(String slug, Integer excludeId) {
        if (slug == null || slug.trim().isEmpty()) {
            return null;
        }
        String s = slug.trim().toLowerCase();
        if (!s.matches("[a-z0-9-]{1,100}")) {
            throw new BlogException("自定义链接只能包含小写字母、数字和连字符（-），最长 100 字符");
        }
        int used = blogMapper.countBySlug(s, excludeId == null ? -1 : excludeId);
        if (used > 0) {
            throw new BlogException("自定义链接 \"" + s + "\" 已被其他文章占用");
        }
        return s;
    }

    @Override
    public void updatePassword(Integer id, String password) {
        blogMapper.updatePassword(id, password);
    }
}
