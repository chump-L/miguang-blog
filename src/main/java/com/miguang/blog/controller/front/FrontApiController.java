package com.miguang.blog.controller.front;

import com.miguang.blog.common.Constants;
import com.miguang.blog.common.Result;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.entity.Comment;
import com.miguang.blog.entity.Message;
import com.miguang.blog.entity.User;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.CommentService;
import com.miguang.blog.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 前台交互接口：评论、留言、点赞
 * <p>
 * 判断"是否为管理员回复"的依据是 Session 里有没有登录用户，
 * 而不是前端传过来的字段 —— 前端传的一律不信。
 * <p>
 * 防刷设计（参考 Halo / mblog 的防垃圾策略）：
 * 1. 点赞按会话去重，同一会话对同一篇博客只能赞一次；
 * 2. 评论 / 留言限流，同一会话两次发言至少间隔 10 秒。
 */
@RestController
@RequestMapping("/api")
public class FrontApiController {

    /** 两次评论 / 留言的最小间隔（毫秒） */
    private static final long POST_INTERVAL_MILLIS = 10 * 1000L;

    private static final String SESSION_LIKED_BLOGS = "likedBlogs";
    private static final String SESSION_LAST_POST = "lastPostTime";

    @Autowired
    private CommentService commentService;

    @Autowired
    private com.miguang.blog.service.ConfigService configService;
    @Autowired
    private MessageService messageService;
    @Autowired
    private BlogService blogService;
    @Autowired
    private com.miguang.blog.service.impl.NotifyService notifyService;
    @Autowired
    private com.miguang.blog.service.FriendLinkService friendLinkService;

    /**
     * 算术验证码校验（访客评论 / 留言）：管理员登录态免验。
     * 无论对错都立即删除 session 里的答案 —— 一次性，重放无效。
     */
    private String checkCaptcha(String captcha, HttpServletRequest request) {
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        if (loginUser != null) {
            return null;
        }
        HttpSession session = request.getSession();
        Object expect = session.getAttribute(Constants.SESSION_CAPTCHA);
        session.removeAttribute(Constants.SESSION_CAPTCHA);
        if (expect == null) {
            return "验证码已过期，请点击图片刷新后重试";
        }
        if (captcha == null || !captcha.trim().equals(String.valueOf(expect))) {
            return "验证码不对，再看看图里的算术题";
        }
        return null;
    }

    /**
     * 敏感词校验（对标 OneBlog 的评论过滤）：
     * 词库在后台"系统设置"里维护，逗号或换行分隔，留空 = 不启用。
     * 管理员自己的发言不校验。
     */
    private String checkCensor(String content, HttpServletRequest request) {
        if (content == null || content.trim().isEmpty()) {
            return null;
        }
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        if (loginUser != null) {
            return null;
        }
        String words = configService.get(com.miguang.blog.service.ConfigService.KEY_SENSITIVE_WORDS, "");
        if (words == null || words.trim().isEmpty()) {
            return null;
        }
        for (String w : words.split("[,，\n\r]+")) {
            String word = w.trim();
            if (!word.isEmpty() && content.contains(word)) {
                return "内容包含不允许的词，请修改后再发表";
            }
        }
        return null;
    }

    /**
     * 发表评论 / 回复（parentId 不为 0 即为楼中楼回复）
     */
    @PostMapping("/comment")
    public Result<Map<String, Object>> comment(@RequestBody Comment comment,
                                               @RequestHeader(value = "X-Captcha", required = false) String captcha,
                                               HttpServletRequest request) {
        // 验证码先于限流校验：输了错的码不该消耗 10 秒发言窗口
        String captchaErr = checkCaptcha(captcha, request);
        if (captchaErr != null) {
            return Result.fail(captchaErr);
        }
        String censorErr = checkCensor(comment.getContent(), request);
        if (censorErr != null) {
            return Result.fail(censorErr);
        }
        String throttle = checkPostInterval(request.getSession());
        if (throttle != null) {
            return Result.fail(throttle);
        }
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        if (loginUser != null) {
            comment.setIsAdmin(Constants.ADMIN_YES);
            comment.setNickname(loginUser.getNickname() == null ? loginUser.getUsername() : loginUser.getNickname());
            comment.setAvatar(loginUser.getAvatar());
            comment.setEmail(loginUser.getEmail());
        } else {
            comment.setIsAdmin(Constants.ADMIN_NO);
        }
        commentService.add(comment);

        // 访客评论 -> 异步邮件提醒站长（未配置 SMTP 时内部静默跳过）
        if (loginUser == null) {
            notifyService.notifyAdmin("评论", comment.getNickname(), comment.getContent());
        }
        // 楼中楼回复 -> 异步邮件通知被回复的访客（对方留了邮箱才发）
        notifyRepliedVisitor(comment, loginUser);

        Map<String, Object> data = new HashMap<>();
        data.put("isAdmin", comment.getIsAdmin());
        data.put("nickname", comment.getNickname());
        // 评论先审后显开关打开时，访客评论进入待审队列，前台不可见
        boolean pending = comment.getVisible() != null && comment.getVisible() == Constants.COMMENT_PENDING;
        data.put("pending", pending);
        return Result.ok(pending ? "评论已提交，管理员审核通过后将展示" : "评论发表成功", data);
    }

    /**
     * 发表留言 / 回复留言
     */
    @PostMapping("/message")
    public Result<Map<String, Object>> message(@RequestBody Message message,
                                               @RequestHeader(value = "X-Captcha", required = false) String captcha,
                                               HttpServletRequest request) {
        String captchaErr = checkCaptcha(captcha, request);
        if (captchaErr != null) {
            return Result.fail(captchaErr);
        }
        String censorErr = checkCensor(message.getContent(), request);
        if (censorErr != null) {
            return Result.fail(censorErr);
        }
        String throttle = checkPostInterval(request.getSession());
        if (throttle != null) {
            return Result.fail(throttle);
        }
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        if (loginUser != null) {
            message.setIsAdmin(Constants.ADMIN_YES);
            message.setNickname(loginUser.getNickname() == null ? loginUser.getUsername() : loginUser.getNickname());
            message.setAvatar(loginUser.getAvatar());
        } else {
            message.setIsAdmin(Constants.ADMIN_NO);
        }
        messageService.add(message);

        // 访客留言 -> 异步邮件提醒站长
        if (loginUser == null) {
            notifyService.notifyAdmin("留言", message.getNickname(), message.getContent());
        }

        Map<String, Object> data = new HashMap<>();
        data.put("isAdmin", message.getIsAdmin());
        return Result.ok("留言成功", data);
    }

    /**
     * 点赞（同一会话对同一篇博客只能赞一次，防连点 / 脚本刷赞）
     */
    @PostMapping("/like")
    public Result<Integer> like(@RequestParam Integer id, HttpServletRequest request) {
        if (id == null || blogService.getById(id) == null) {
            return Result.fail("博客不存在");
        }
        HttpSession session = request.getSession();
        @SuppressWarnings("unchecked")
        Set<Integer> liked = (Set<Integer>) session.getAttribute(SESSION_LIKED_BLOGS);
        if (liked == null) {
            liked = new HashSet<Integer>();
            session.setAttribute(SESSION_LIKED_BLOGS, liked);
        }
        synchronized (liked) {
            if (!liked.add(id)) {
                return Result.fail("已经点过赞啦，感谢支持");
            }
        }
        blogService.like(id);
        return Result.ok("感谢点赞", blogService.getById(id).getLikeCount());
    }

    /**
     * 友链在线申请（对标 OneBlog）：落库为待审，博主后台审核通过后才在前台展示。
     * 同样吃 10 秒限流 + URL 去重，防脚本刷申请。
     */
    /**
     * 搜索输入建议（对标 Butterfly 本地搜索的实时建议）：
     * 返回前 8 篇命中文章的标题/链接，前端做下拉与高亮。
     */
    @GetMapping("/search/suggest")
    public Result<Object> suggest(@RequestParam("q") String q) {
        String kw = q == null ? "" : q.trim();
        if (kw.length() > 50) {
            kw = kw.substring(0, 50);   // 与页面搜索同一上限，防超长串打 DB
        }
        if (kw.isEmpty()) {
            return Result.ok("", java.util.Collections.emptyList());
        }
        List<Blog> blogs = blogService.page(1, 8, kw, null, null, null, 1, "new").getList();
        java.util.List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (Blog b : blogs) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", b.getId());
            item.put("title", b.getTitle());
            item.put("slug", b.getSlug());
            items.add(item);
        }
        return Result.ok("", items);
    }

    @PostMapping("/friend/apply")
    public Result<Object> applyFriend(@RequestBody com.miguang.blog.entity.FriendLink link,
                                      HttpServletRequest request) {
        String throttle = checkPostInterval(request.getSession());
        if (throttle != null) {
            return Result.fail(throttle);
        }
        friendLinkService.apply(link);
        return Result.ok("申请已提交，站长审核通过后就会出现在友链页", null);
    }

    /**
     * 评论 / 留言限流：距上次发言不足 10 秒时拒绝，返回可读提示。
     * 防的是脚本灌水，正常访客几乎感知不到。
     */
    private String checkPostInterval(HttpSession session) {
        long now = System.currentTimeMillis();
        Object last = session.getAttribute(SESSION_LAST_POST);
        if (last instanceof Long && now - (Long) last < POST_INTERVAL_MILLIS) {
            long remainSec = (POST_INTERVAL_MILLIS - (now - (Long) last)) / 1000L + 1;
            return "发言太频繁啦，请 " + remainSec + " 秒后再试";
        }
        session.setAttribute(SESSION_LAST_POST, now);
        return null;
    }

    /**
     * 楼中楼回复时给被回复的访客发一封提醒邮件（对齐 OneBlog / Halo）。
     * 触发条件：是回复（parentId != 0）、被回复人留了邮箱、被回复人不是管理员、
     * 且不是自己回复自己。任何一步不满足都安静跳过。
     */
    private void notifyRepliedVisitor(Comment comment, User loginUser) {
        if (comment.getParentId() == null || comment.getParentId() == Constants.TOP_LEVEL) {
            return;
        }
        Comment parent = commentService.getById(comment.getParentId());
        if (parent == null || parent.getEmail() == null || parent.getEmail().trim().isEmpty()
                || parent.getIsAdmin() != null && parent.getIsAdmin() == Constants.ADMIN_YES) {
            return;
        }
        if (loginUser != null && parent.getEmail().equals(loginUser.getEmail())) {
            return;   // 管理员回复自己，不用通知
        }
        if (loginUser == null && parent.getEmail().equals(comment.getEmail())) {
            return;   // 同一访客自己回复自己
        }
        Blog blog = null;
        try {
            blog = blogService.getById(comment.getBlogId());
        } catch (Exception ignore) {
            // 文章可能已被删除，标题用占位
        }
        notifyService.notifyReply(parent.getEmail(), parent.getNickname(),
                comment.getNickname(), comment.getContent(),
                blog == null ? "博客文章" : blog.getTitle(),
                "/blog/" + comment.getBlogId());
    }
}
