package com.miguang.blog.service.impl;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.miguang.blog.common.BlogException;
import com.miguang.blog.common.Constants;
import com.miguang.blog.common.PageResult;
import com.miguang.blog.common.Utils;
import com.miguang.blog.entity.Comment;
import com.miguang.blog.mapper.CommentMapper;
import com.miguang.blog.service.CommentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 评论业务实现 —— 重点是"楼中楼"
 * <p>
 * 实现思路（博客里提到的难点）：
 * 表里只有一个 parent_id 自关联字段，一次把所有评论查出来，
 * 第一遍用 Map 建立 id -> 实体的索引，第二遍按 parentId 挂到父节点的 children 上。
 * 这样只查一次库就能拿到任意深度的树，避免递归查库（N+1 问题）。
 */
@Service
public class CommentServiceImpl implements CommentService {

    private static final Logger log = LoggerFactory.getLogger(CommentServiceImpl.class);

    @Autowired
    private CommentMapper commentMapper;

    @Autowired
    private com.miguang.blog.service.ConfigService configService;

    @Override
    public List<Comment> listTree(Integer blogId) {
        List<Comment> all = commentMapper.selectByBlogId(blogId);

        Map<Integer, Comment> index = new LinkedHashMap<>();
        for (Comment c : all) {
            c.setChildren(new ArrayList<Comment>());
            index.put(c.getId(), c);
        }

        List<Comment> roots = new ArrayList<>();
        for (Comment c : all) {
            Integer pid = c.getParentId();
            boolean isTop = pid == null || pid == Constants.TOP_LEVEL;
            if (isTop) {
                roots.add(c);
                continue;
            }
            Comment parent = index.get(pid);
            if (parent != null) {
                // 标记"回复 @某人"
                c.setReplyToNickname(parent.getNickname());
                parent.getChildren().add(c);
            } else {
                // 父评论已被删除，兜底为顶层，避免这条评论凭空消失
                roots.add(c);
            }
        }
        return roots;
    }

    @Override
    public PageResult<Comment> page(int pageNum, int pageSize, String keyword, Integer blogId, Integer onlyAdmin) {
        return page(pageNum, pageSize, keyword, blogId, onlyAdmin, null);
    }

    @Override
    public PageResult<Comment> page(int pageNum, int pageSize, String keyword, Integer blogId,
                                    Integer onlyAdmin, Integer onlyVisible) {
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", keyword);
        params.put("blogId", blogId);
        params.put("onlyAdmin", onlyAdmin);
        params.put("onlyVisible", onlyVisible);

        PageHelper.startPage(pageNum, pageSize);
        List<Comment> list = commentMapper.selectPage(params);
        PageInfo<Comment> info = new PageInfo<>(list);
        return new PageResult<>(info.getList(), info.getTotal(), info.getPageNum(), info.getPageSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int add(Comment comment) {
        if (comment.getContent() == null || comment.getContent().trim().isEmpty()) {
            throw new BlogException("评论内容不能为空");
        }
        if (comment.getBlogId() == null) {
            throw new BlogException("缺少博客 id");
        }
        // 长度校验放在转义之前 —— 转义会把 < 变成 &lt;，转义后再比就不准了
        String rawContent = comment.getContent().trim();
        if (rawContent.length() > Constants.MAX_CONTENT_LEN) {
            throw new BlogException("评论内容最多 " + Constants.MAX_CONTENT_LEN + " 字，当前 " + rawContent.length() + " 字");
        }
        // 防 XSS：转义尖括号，换行保留给前端 nl2br 处理
        comment.setContent(Utils.escapeHtml(rawContent));

        if (comment.getNickname() == null || comment.getNickname().trim().isEmpty()) {
            comment.setNickname("匿名网友");
        } else {
            String nick = comment.getNickname().trim();
            if (nick.length() > Constants.MAX_NICKNAME_LEN) {
                throw new BlogException("昵称最多 " + Constants.MAX_NICKNAME_LEN + " 个字，当前 " + nick.length() + " 个");
            }
            comment.setNickname(Utils.escapeHtml(nick));
        }
        if (comment.getEmail() != null && comment.getEmail().trim().length() > Constants.MAX_EMAIL_LEN) {
            throw new BlogException("邮箱地址太长了");
        }
        if (comment.getParentId() == null) {
            comment.setParentId(Constants.TOP_LEVEL);
        }
        if (comment.getIsAdmin() == null) {
            comment.setIsAdmin(Constants.ADMIN_NO);
        }
        comment.setCreateTime(new Date());
        // 评论先审后显（对齐 OneBlog 的评论审核）：开关打开时，访客评论先进待审队列，
        // 管理员自己的回复不受限制；insert 之后 comment.visible 可供控制器提示用
        boolean audit = auditEnabled();
        if (comment.getIsAdmin() != null && comment.getIsAdmin() == Constants.ADMIN_YES) {
            comment.setVisible(Constants.COMMENT_VISIBLE);
        } else {
            comment.setVisible(audit ? Constants.COMMENT_PENDING : Constants.COMMENT_VISIBLE);
        }
        return commentMapper.insert(comment);
    }

    @Override
    public Comment getById(Integer id) {
        return id == null ? null : commentMapper.selectById(id);
    }

    @Override
    public int setVisible(Integer id, Integer visible) {
        if (id == null || visible == null) {
            throw new BlogException("参数不完整");
        }
        return commentMapper.updateVisible(id, visible);
    }

    @Override
    public boolean auditEnabled() {
        return "1".equals(configService.get(com.miguang.blog.service.ConfigService.KEY_COMMENT_AUDIT, "0"));
    }

    @Override
    public int pendingCount() {
        return commentMapper.countPending();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(Integer id) {
        // 子评论提升为顶层，避免出现找不到父节点的孤儿回复
        commentMapper.resetParent(id);
        int rows = commentMapper.deleteById(id);
        log.info("删除评论 id={}，其子评论已提升为顶层", id);
        return rows;
    }

    @Override
    public int countAll() {
        return commentMapper.countAll();
    }

    @Override
    public List<Comment> recent(int limit) {
        return commentMapper.selectRecent(limit);
    }

    @Override
    public int unreadCount() {
        return commentMapper.countUnread();
    }

    @Override
    public int markAllRead() {
        return commentMapper.markAllRead();
    }
}
