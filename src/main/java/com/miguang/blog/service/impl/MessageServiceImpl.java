package com.miguang.blog.service.impl;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.miguang.blog.common.BlogException;
import com.miguang.blog.common.Constants;
import com.miguang.blog.common.PageResult;
import com.miguang.blog.common.Utils;
import com.miguang.blog.entity.Message;
import com.miguang.blog.mapper.MessageMapper;
import com.miguang.blog.service.MessageService;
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
 * 留言板实现 —— 楼中楼组装逻辑与评论一致
 */
@Service
public class MessageServiceImpl implements MessageService {

    private static final Logger log = LoggerFactory.getLogger(MessageServiceImpl.class);

    @Autowired
    private MessageMapper messageMapper;

    @Override
    public List<Message> listTree() {
        List<Message> all = messageMapper.selectAll();

        Map<Integer, Message> index = new LinkedHashMap<>();
        for (Message m : all) {
            m.setChildren(new ArrayList<Message>());
            index.put(m.getId(), m);
        }

        List<Message> roots = new ArrayList<>();
        for (Message m : all) {
            Integer pid = m.getParentId();
            if (pid == null || pid == Constants.TOP_LEVEL) {
                roots.add(m);
                continue;
            }
            Message parent = index.get(pid);
            if (parent != null) {
                m.setReplyToNickname(parent.getNickname());
                parent.getChildren().add(m);
            } else {
                roots.add(m);
            }
        }
        return roots;
    }

    @Override
    public PageResult<Message> page(int pageNum, int pageSize, String keyword) {
        Map<String, Object> params = new HashMap<>();
        params.put("keyword", keyword);

        PageHelper.startPage(pageNum, pageSize);
        List<Message> list = messageMapper.selectPage(params);
        PageInfo<Message> info = new PageInfo<>(list);
        return new PageResult<>(info.getList(), info.getTotal(), info.getPageNum(), info.getPageSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int add(Message message) {
        if (message.getContent() == null || message.getContent().trim().isEmpty()) {
            throw new BlogException("留言内容不能为空");
        }
        // 长度校验放在转义之前 —— 转义会把 < 变成 &lt;，转义后再比就不准了
        String rawContent = message.getContent().trim();
        if (rawContent.length() > Constants.MAX_CONTENT_LEN) {
            throw new BlogException("留言内容最多 " + Constants.MAX_CONTENT_LEN + " 字，当前 " + rawContent.length() + " 字");
        }
        message.setContent(Utils.escapeHtml(rawContent));

        if (message.getNickname() == null || message.getNickname().trim().isEmpty()) {
            message.setNickname("匿名网友");
        } else {
            String nick = message.getNickname().trim();
            if (nick.length() > Constants.MAX_NICKNAME_LEN) {
                throw new BlogException("昵称最多 " + Constants.MAX_NICKNAME_LEN + " 个字，当前 " + nick.length() + " 个");
            }
            message.setNickname(Utils.escapeHtml(nick));
        }
        if (message.getParentId() == null) {
            message.setParentId(Constants.TOP_LEVEL);
        }
        if (message.getIsAdmin() == null) {
            message.setIsAdmin(Constants.ADMIN_NO);
        }
        message.setCreateTime(new Date());
        return messageMapper.insert(message);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(Integer id) {
        messageMapper.resetParent(id);
        int rows = messageMapper.deleteById(id);
        log.info("删除留言 id={}", id);
        return rows;
    }

    @Override
    public int countAll() {
        return messageMapper.countAll();
    }

    @Override
    public int unreadCount() {
        return messageMapper.countUnread();
    }

    @Override
    public int markAllRead() {
        return messageMapper.markAllRead();
    }
}
