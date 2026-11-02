package com.miguang.blog.mapper;

import com.miguang.blog.entity.Message;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 留言板数据访问
 */
@Mapper
public interface MessageMapper {

    int insert(Message message);

    int deleteById(@Param("id") Integer id);

    Message selectById(@Param("id") Integer id);

    /** 全部留言（服务层组装楼中楼） */
    List<Message> selectAll();

    /** 后台分页查询 */
    List<Message> selectPage(Map<String, Object> params);

    int countAll();

    int resetParent(@Param("parentId") Integer parentId);

    /** 未读游客留言数（后台侧栏徽标用） */
    int countUnread();

    /** 全部标记为已读 */
    int markAllRead();
}
