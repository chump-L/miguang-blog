package com.miguang.blog.service;

import com.miguang.blog.common.PageResult;
import com.miguang.blog.entity.Message;

import java.util.List;

/**
 * 留言板业务接口
 */
public interface MessageService {

    /** 楼中楼结构的全部留言 */
    List<Message> listTree();

    PageResult<Message> page(int pageNum, int pageSize, String keyword);

    int add(Message message);

    int delete(Integer id);

    int countAll();

    /** 未读游客留言数（后台侧栏徽标） */
    int unreadCount();

    /** 全部标为已读（进后台留言管理页时调用） */
    int markAllRead();
}
