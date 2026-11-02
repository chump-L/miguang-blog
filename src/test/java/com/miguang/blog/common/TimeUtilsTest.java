package com.miguang.blog.common;

import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TimeUtils 单元测试：字数统计 / 阅读时长 / 相对时间（纯函数，无 Spring 上下文）
 */
class TimeUtilsTest {

    @Test
    void wordCount_nullAndEmpty() {
        assertEquals(0, TimeUtils.wordCount(null));
        assertEquals(0, TimeUtils.wordCount(""));
    }

    @Test
    void wordCount_stripsHtmlAndWhitespace() {
        // HTML 标签与空白都不计入字数："你好世界啊"5 + "再见"2 = 7
        assertEquals(7, TimeUtils.wordCount("<p>你好世界啊</p>\n<p>再见</p>"));
        // 换行、缩进不算字
        assertEquals(2, TimeUtils.wordCount("<div>\n  你好\n</div>"));
    }

    @Test
    void readTime_minimumOneMinute() {
        assertEquals("1 分钟", TimeUtils.readTime(null));
        assertEquals("1 分钟", TimeUtils.readTime("短文"));
        // 801 个字 / 400 → ceil = 3 分钟
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 801; i++) {
            longText.append('字');
        }
        assertEquals("3 分钟", TimeUtils.readTime(longText.toString()));
    }

    @Test
    void ago_nullIsSafe() {
        assertEquals("", TimeUtils.ago(null));
    }

    @Test
    void ago_relativeBuckets() {
        long now = System.currentTimeMillis();
        assertTrue(TimeUtils.ago(new Date(now - 30_000L)).contains("刚刚"));
        assertTrue(TimeUtils.ago(new Date(now - 5 * 60_000L)).contains("5 分钟前"));
        assertTrue(TimeUtils.ago(new Date(now - 3 * 3_600_000L)).contains("3 小时前"));
        assertTrue(TimeUtils.ago(new Date(now - 2 * 86_400_000L)).contains("2 天前"));
        // 未来时间按 0 处理，不抛异常不出现负数
        assertFalse(TimeUtils.ago(new Date(now + 86_400_000L)).startsWith("-"));
    }

    @Test
    void fmt_nullIsSafe() {
        assertEquals("", TimeUtils.fmt(null, "yyyy-MM-dd"));
        assertEquals("", TimeUtils.week(null));
    }
}
