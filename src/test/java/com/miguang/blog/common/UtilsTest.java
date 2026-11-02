package com.miguang.blog.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Utils 工具类测试：XSS 转义 / 自动摘要
 */
class UtilsTest {

    @Test
    void escapeHtml_neutralizesScriptTag() {
        String out = Utils.escapeHtml("<script>alert('x')</script>");
        assertFalse(out.contains("<"));
        assertFalse(out.contains(">"));
        assertFalse(out.contains("'"));
        assertEquals("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;", out);
    }

    @Test
    void escapeHtml_escapesAmpersandFirst() {
        // & 必须最先转义，否则会产生 &amp;lt; 双重转义错误
        assertEquals("&amp;", Utils.escapeHtml("&"));
    }

    @Test
    void escapeHtml_nullSafe() {
        assertNull(Utils.escapeHtml(null));
    }

    @Test
    void autoSummary_stripsTagsAndTruncates() {
        String html = "<p>第一段内容。</p><p>第二段内容。</p>";
        String s = Utils.autoSummary(html, 6);
        // 超长截取为"前 6 字 + 省略号"
        assertEquals("第一段内容。...", s);
        // 不超过上限时原样返回、不带省略号（全文共 12 字）
        assertEquals("第一段内容。第二段内容。", Utils.autoSummary(html, 30));
    }
}
