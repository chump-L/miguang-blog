package com.miguang.blog.mapper;

import com.miguang.blog.entity.Comment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 博客评论数据访问
 */
@Mapper
public interface CommentMapper {

    int insert(Comment comment);

    /** 审核状态切换：visible 1 = 展示，0 = 待审（隐藏） */
    int updateVisible(@Param("id") Integer id, @Param("visible") Integer visible);

    int deleteById(@Param("id") Integer id);

    Comment selectById(@Param("id") Integer id);

    /** 某篇博客下的全部评论（不做分页，服务层再组装楼中楼） */
    List<Comment> selectByBlogId(@Param("blogId") Integer blogId);

    /** 后台评论列表：支持关键字 / 只看管理员 */
    List<Comment> selectPage(Map<String, Object> params);

    int countAll();

    /** 最新评论（侧边栏 / 后台仪表盘） */
    List<Comment> selectRecent(@Param("limit") int limit);

    int deleteByBlogId(@Param("blogId") Integer blogId);

    /** 批量把子评论的 parentId 指向顶层，避免删父评论后子评论成为孤儿 */
    int resetParent(@Param("parentId") Integer parentId);

    /** 未读游客评论数（后台侧栏徽标用） */
    int countUnread();

    /** 全部标记为已读 */
    int markAllRead();

    /** 待审核评论数（评论先审后显开关打开时，后台侧栏徽标） */
    int countPending();
}
