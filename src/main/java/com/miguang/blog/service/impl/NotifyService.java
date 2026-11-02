package com.miguang.blog.service.impl;

import com.miguang.blog.config.SiteProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 站长邮件通知（对齐 Halo 的邮件通知能力，轻量版）：
 * 有访客评论 / 留言时发一封提醒邮件。
 * <p>
 * 完全可选：application.yml 里 spring.mail.host 没配置就什么都不发，
 * 一个依赖都不会报错；配置后走 @Async 线程池发送，不阻塞评论接口。
 * <p>
 * 配置示例（QQ 邮箱，密码填授权码）：
 * <pre>
 * spring:
 *   mail:
 *     host: smtp.qq.com
 *     port: 465
 *     username: you@qq.com
 *     password: xxxxxxxx
 *     properties:
 *       mail.smtp.ssl.enable: true
 * </pre>
 */
@Service
public class NotifyService {

    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);

    @Autowired
    private SiteProperties siteProperties;

    /** host 没配置时 Boot 不会创建 JavaMailSender bean，所以允许注入为 null */
    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    /**
     * 通知站长：有新的访客评论 / 留言。
     * 异步发送，失败只记日志，绝不影响评论本身。
     */
    @Async
    public void notifyAdmin(String type, String nickname, String content) {
        if (mailSender == null || mailHost == null || mailHost.trim().isEmpty()) {
            return;   // 未配置邮件服务，静默跳过
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailFrom);
            msg.setTo(siteProperties.getAuthorEmail());
            msg.setSubject("【" + siteProperties.getBlogName() + "】新的" + type + "来自 " + nickname);
            msg.setText("访客 " + nickname + " 发表了新的" + type + "：\n\n"
                    + content + "\n\n请登录后台查看与回复。");
            mailSender.send(msg);
            log.info("已发送{}通知邮件给站长", type);
        } catch (Exception e) {
            log.warn("{}通知邮件发送失败（不影响评论提交）：{}", type, e.getMessage());
        }
    }

    /**
     * 通知被回复的访客：你的评论有新回复了（对齐 OneBlog / Halo 的"回复邮件通知"）。
     * 只有对方留了邮箱才会发；异步发送，失败只记日志。
     *
     * @param toEmail    被回复人邮箱
     * @param toNickname 被回复人昵称
     * @param replier    回复人昵称
     * @param content    回复内容
     * @param blogTitle  所属文章标题
     * @param blogPath   文章站内路径（如 /blog/12），站点域名配置了会拼成完整链接
     */
    @Async
    public void notifyReply(String toEmail, String toNickname, String replier,
                            String content, String blogTitle, String blogPath) {
        if (toEmail == null || toEmail.trim().isEmpty() || !toEmail.contains("@")) {
            return;   // 没留邮箱，无从通知
        }
        if (mailSender == null || mailHost == null || mailHost.trim().isEmpty()) {
            return;   // 未配置邮件服务，静默跳过
        }
        try {
            String siteUrl = siteProperties.getSiteUrl();
            String link = (siteUrl == null || siteUrl.trim().isEmpty())
                    ? blogPath : siteUrl.replaceAll("/+$", "") + blogPath;
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailFrom);
            msg.setTo(toEmail.trim());
            msg.setSubject("【" + siteProperties.getBlogName() + "】" + replier + " 回复了你的评论");
            msg.setText("Hi " + toNickname + "：\n\n"
                    + "你在《" + blogTitle + "》下的评论有了新回复：\n\n"
                    + "------------------------\n"
                    + replier + " 说：\n" + content + "\n"
                    + "------------------------\n\n"
                    + "点击查看：" + link + "\n\n"
                    + "（如果这不是你的操作，请忽略本邮件）");
            mailSender.send(msg);
            log.info("已发送回复通知邮件给 {}", toNickname);
        } catch (Exception e) {
            log.warn("回复通知邮件发送失败（不影响评论提交）：{}", e.getMessage());
        }
    }
}
