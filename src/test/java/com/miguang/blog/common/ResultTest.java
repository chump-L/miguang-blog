package com.miguang.blog.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 统一响应体结构测试
 */
class ResultTest {

    @Test
    void ok_carriesData() {
        Result<String> r = Result.ok("数据");
        assertEquals(200, r.getCode());
        assertEquals("数据", r.getData());
    }

    @Test
    void ok_withCustomMsg() {
        Result<Integer> r = Result.ok("评论发表成功", 1);
        assertEquals(200, r.getCode());
        assertEquals("评论发表成功", r.getMsg());
        assertEquals(1, r.getData());
    }

    @Test
    void fail_defaultsTo500() {
        Result<Void> r = Result.fail("验证码不对");
        assertEquals(500, r.getCode());
        assertEquals("验证码不对", r.getMsg());
        assertNull(r.getData());
    }

    @Test
    void fail_withCustomCode() {
        Result<Void> r = Result.fail(401, "请先登录");
        assertEquals(401, r.getCode());
    }
}
