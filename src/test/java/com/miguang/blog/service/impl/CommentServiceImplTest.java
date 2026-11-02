package com.miguang.blog.service.impl;

import com.miguang.blog.common.BlogException;
import com.miguang.blog.common.Constants;
import com.miguang.blog.entity.Comment;
import com.miguang.blog.mapper.CommentMapper;
import com.miguang.blog.service.ConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 评论校验链路单元测试（Mockito，不起 Spring 容器）：
 * 覆盖非空/长度校验、XSS 转义、匿名昵称兜底、先审后显开关。
 */
class CommentServiceImplTest {

    @Mock
    private CommentMapper commentMapper;

    @Mock
    private ConfigService configService;

    @InjectMocks
    private CommentServiceImpl service;

    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        when(commentMapper.insert(any(Comment.class))).thenReturn(1);
    }

    private Comment validComment() {
        Comment c = new Comment();
        c.setBlogId(1);
        c.setContent("正常评论内容");
        return c;
    }

    @Test
    void add_rejectsBlankContent() {
        Comment c = validComment();
        c.setContent("   ");
        assertThrows(BlogException.class, () -> service.add(c));
    }

    @Test
    void add_rejectsMissingBlogId() {
        Comment c = validComment();
        c.setBlogId(null);
        assertThrows(BlogException.class, () -> service.add(c));
    }

    @Test
    void add_rejectsOverlongContent() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= Constants.MAX_CONTENT_LEN; i++) {
            sb.append('字');
        }
        Comment c = validComment();
        c.setContent(sb.toString());
        BlogException ex = assertThrows(BlogException.class, () -> service.add(c));
        assertTrue(ex.getMessage().contains("最多"));
    }

    @Test
    void add_rejectsOverlongNickname() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= Constants.MAX_NICKNAME_LEN; i++) {
            sb.append('昵');
        }
        Comment c = validComment();
        c.setNickname(sb.toString());
        assertThrows(BlogException.class, () -> service.add(c));
    }

    @Test
    void add_escapesHtmlToPreventXss() {
        Comment c = validComment();
        c.setContent("<script>alert(1)</script>");
        service.add(c);
        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentMapper).insert(captor.capture());
        // 落库的内容里不允许出现裸尖括号
        assertFalse(captor.getValue().getContent().contains("<"));
        assertTrue(captor.getValue().getContent().contains("&lt;script&gt;"));
    }

    @Test
    void add_blankNicknameFallsBackToAnonymous() {
        Comment c = validComment();
        c.setNickname("  ");
        service.add(c);
        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentMapper).insert(captor.capture());
        assertEquals("匿名网友", captor.getValue().getNickname());
    }

    @Test
    void add_defaultsTopLevelAndVisibleWhenAuditOff() {
        when(configService.get(com.miguang.blog.service.ConfigService.KEY_COMMENT_AUDIT, "0")).thenReturn("0");
        Comment c = validComment();
        service.add(c);
        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentMapper).insert(captor.capture());
        assertEquals(Constants.TOP_LEVEL, captor.getValue().getParentId());
        assertEquals(Constants.ADMIN_NO, captor.getValue().getIsAdmin());
        assertEquals(Constants.COMMENT_VISIBLE, captor.getValue().getVisible());
    }

    @Test
    void add_auditOnHoldsVisitorCommentPending() {
        when(configService.get(com.miguang.blog.service.ConfigService.KEY_COMMENT_AUDIT, "0")).thenReturn("1");
        Comment c = validComment();
        service.add(c);
        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentMapper).insert(captor.capture());
        assertEquals(Constants.COMMENT_PENDING, captor.getValue().getVisible());
    }

    @Test
    void add_auditOnButAdminReplyAlwaysVisible() {
        when(configService.get(com.miguang.blog.service.ConfigService.KEY_COMMENT_AUDIT, "0")).thenReturn("1");
        Comment c = validComment();
        c.setIsAdmin(Constants.ADMIN_YES);
        service.add(c);
        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentMapper).insert(captor.capture());
        assertEquals(Constants.COMMENT_VISIBLE, captor.getValue().getVisible());
    }
}
