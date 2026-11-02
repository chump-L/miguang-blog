package com.miguang.blog.service;

import com.miguang.blog.common.PageResult;
import com.miguang.blog.entity.Comment;

import java.util.List;

/**
 * 博客评论业务接口（核心是楼中楼）
 */
public interface CommentService {

    /** 组装成楼中楼树：顶层评论 + 其下所有回复 */
    List<Comment> listTree(Integer blogId);

    PageResult<Comment> page(int pageNum, int pageSize, String keyword, Integer blogId, Integer onlyAdmin);

    /** 后台评论分页（带待审筛选：onlyVisible=1 表示只看待审核） */
    PageResult<Comment> page(int pageNum, int pageSize, String keyword, Integer blogId, Integer onlyAdmin, Integer onlyVisible);

    int add(Comment comment);

    /** 按id取单条评论（回复邮件通知要用被回复人的昵称 / 邮箱） */
    Comment getById(Integer id);

    /** 审核状态切换：1 = 通过展示，0 = 隐藏（先审后显） */
    int setVisible(Integer id, Integer visible);

    /** 当前是否开启了"评论先审后显"（t_config 的 comment_audit 开关） */
    boolean auditEnabled();

    /** 待审核评论数（后台侧栏徽标） */
    int pendingCount();

    /** 删除评论：其子评论提升为顶层，避免出现"孤儿回复" */
    int delete(Integer id);

    int countAll();

    List<Comment> recent(int limit);

    /** 未读游客评论数（后台侧栏徽标） */
    int unreadCount();

    /** 全部标为已读（进后台评论管理页时调用） */
    int markAllRead();
}
