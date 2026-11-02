package com.miguang.blog.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * 进程内缓存配置（Caffeine）。
 * <p>
 * 只缓存"读多写少"的热点数据，写操作在 Service 层用 @CacheEvict 主动失效：
 * <ul>
 *   <li>hot        —— 热门文章（每页侧栏都在用）</li>
 *   <li>recommend  —— 推荐位文章</li>
 *   <li>tagCloud   —— 标签云</li>
 *   <li>categories —— 导航分类（含文章计数，全局导航用）</li>
 * </ul>
 * 后台文章 / 分类变动时缓存整体清空，最多 10 分钟自动过期，个人博客量级够用。
 */
@Configuration
public class CacheConfig {

    /** 缓存名集中定义，Service 层引用同一份 */
    public static final String HOT = "hot";
    public static final String RECOMMEND = "recommend";
    public static final String TAG_CLOUD = "tagCloud";
    public static final String CATEGORIES = "categories";
    public static final String SITE_STATS = "siteStats";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager(HOT, RECOMMEND, TAG_CLOUD, CATEGORIES, SITE_STATS);
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .maximumSize(100));
        return manager;
    }
}
