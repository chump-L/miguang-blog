package com.miguang.blog.service.impl;

import com.miguang.blog.config.CacheConfig;
import com.miguang.blog.mapper.BlogMapper;
import com.miguang.blog.mapper.CommentMapper;
import com.miguang.blog.mapper.MessageMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 站点统计（对齐 Halo 的"站点统计"插件）：文章数 / 总阅读量 / 评论数 / 留言数。
 * 数据走 Caffeine 缓存（10 分钟），页脚每次渲染都读它，不能每次都打数据库。
 */
@Service
public class SiteStatsService {

    @Autowired
    private BlogMapper blogMapper;
    @Autowired
    private CommentMapper commentMapper;
    @Autowired
    private MessageMapper messageMapper;

    @Cacheable(cacheNames = CacheConfig.SITE_STATS)
    public Map<String, Object> siteStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("blogs", blogMapper.countAll(1));
        stats.put("views", blogMapper.sumViews());
        stats.put("comments", commentMapper.countAll());
        stats.put("messages", messageMapper.countAll());
        return stats;
    }
}
