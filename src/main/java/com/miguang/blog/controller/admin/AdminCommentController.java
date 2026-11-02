package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Constants;
import com.miguang.blog.common.PageResult;
import com.miguang.blog.common.Result;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.entity.Comment;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.CommentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 后台评论管理（含管理员特色回复 + 先审后显审核）
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/comment")
public class AdminCommentController {

    @Autowired
    private CommentService commentService;
    @Autowired
    private BlogService blogService;
    @Autowired
    private com.miguang.blog.service.impl.NotifyService notifyService;

    @GetMapping("/list")
    public String list(@RequestParam(defaultValue = "1") Integer page,
                       @RequestParam(defaultValue = "10") Integer size,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer blogId,
                       @RequestParam(required = false) Integer onlyAdmin,
                       @RequestParam(required = false) Integer onlyVisible,
                       Model model) {
        // 进管理页即视为已读：侧栏徽标在本次渲染仍显示旧值，刷新后清零
        commentService.markAllRead();
        PageResult<Comment> pageResult = commentService.page(page, size, keyword, blogId, onlyAdmin, onlyVisible);
        model.addAttribute("pageResult", pageResult);
        model.addAttribute("keyword", keyword);
        model.addAttribute("blogId", blogId);
        model.addAttribute("onlyAdmin", onlyAdmin);
        model.addAttribute("onlyVisible", onlyVisible);
        model.addAttribute("auditEnabled", commentService.auditEnabled());
        model.addAttribute("pendingCount", commentService.pendingCount());
        return "admin/comment-list";
    }

    /**
     * 管理员回复（在后台直接以管理员身份回帖，前台会显示管理员头像和"博主"标识）。
     * 若被回复的访客留了邮箱，异步发一封提醒邮件（先审后显不影响已通过的父评论）。
     */
    @PostMapping("/reply")
    @ResponseBody
    public Result<Object> reply(@RequestParam Integer blogId,
                                @RequestParam Integer parentId,
                                @RequestParam String content) {
        Comment c = new Comment();
        c.setBlogId(blogId);
        c.setParentId(parentId);
        c.setContent(content);
        c.setNickname("博主");
        c.setIsAdmin(Constants.ADMIN_YES);
        commentService.add(c);

        // 邮件通知被回复的访客（对方留了邮箱、且不是管理员自己才发）
        Comment parent = commentService.getById(parentId);
        if (parent != null && parent.getEmail() != null && !parent.getEmail().trim().isEmpty()
                && (parent.getIsAdmin() == null || parent.getIsAdmin() != Constants.ADMIN_YES)) {
            String title = "博客文章";
            try {
                Blog blog = blogService.getById(blogId);
                if (blog != null) {
                    title = blog.getTitle();
                }
            } catch (Exception ignore) {
            }
            notifyService.notifyReply(parent.getEmail(), parent.getNickname(), "博主",
                    content, title, "/blog/" + blogId);
        }
        return Result.ok("回复成功", null);
    }

    /**
     * 审核切换：通过（visible=1，前台立即可见）/ 撤回（visible=0，前台隐藏）。
     * 对齐 OneBlog 的评论审核。
     */
    @PostMapping("/visible")
    @ResponseBody
    public Result<Object> visible(@RequestParam Integer id, @RequestParam Integer visible) {
        commentService.setVisible(id, visible);
        return Result.ok(visible == Constants.COMMENT_VISIBLE ? "已通过审核" : "已隐藏，待审核", null);
    }

    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        commentService.delete(id);
        return Result.ok("评论已删除", null);
    }
}
