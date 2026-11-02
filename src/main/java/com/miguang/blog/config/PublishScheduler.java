package com.miguang.blog.config;

import com.miguang.blog.service.BlogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时发布：每 30 秒扫描一次，把到达发布时间的草稿自动上线。
 * 对齐 Halo 的"定时发布"能力 —— 博主写完文章选个未来时间，
 * 系统到点自动把 published 从 0 切到 1，无需人工再点发布。
 */
@Component
public class PublishScheduler {

    private static final Logger log = LoggerFactory.getLogger(PublishScheduler.class);

    @Autowired
    private BlogService blogService;

    /** fixedDelay：上一次执行完再计时，避免任务堆积 */
    @Scheduled(fixedDelay = 30_000L, initialDelay = 15_000L)
    public void publishDuePosts() {
        try {
            blogService.publishDue();
        } catch (Exception e) {
            // 定时任务绝不能把整个应用拖挂，异常只记日志
            log.error("定时发布任务执行失败", e);
        }
    }
}
