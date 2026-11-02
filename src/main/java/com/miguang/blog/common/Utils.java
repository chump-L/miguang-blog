package com.miguang.blog.common;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 全局工具：防止 XSS 的简易转义、摘要截取等
 */
public final class Utils {

    private Utils() {
    }

    /**
     * 过滤 <script> 等危险标签。前台允许留下换行，所以只转义尖括号和引号。
     */
    public static String escapeHtml(String raw) {
        if (raw == null) {
            return null;
        }
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     * 自动生成摘要：去掉 HTML 标签后截取前 n 个字符
     */
    public static String autoSummary(String content, int len) {
        if (content == null) {
            return "";
        }
        String plain = content.replaceAll("<[^>]+>", "")
                .replaceAll("[#*`>\\-]", "")
                .replaceAll("\\s+", " ")
                .trim();
        return plain.length() <= len ? plain : plain.substring(0, len) + "...";
    }

    /**
     * 富文本消毒：清理 script 标签、on* 事件属性、javascript: 伪协议等注入向量，
     * 正常排版标签保留。（借鉴 mblog 的 StringEscapeEditor，但比它更克制 ——
     * 那种全局删 eval( / javascript: 的做法会把正文里的代码示例一起毁掉）
     */
    public static String sanitizeRichText(String html) {
        if (html == null || html.isEmpty()) {
            return html;
        }
        String value = html;
        // <script>...</script> 整块删除（含多行）
        value = Pattern.compile("<script[^>]*>.*?</script>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                .matcher(value).replaceAll("");
        // 孤立的 <script> / </script> 标签也删掉
        value = Pattern.compile("</?script[^>]*>", Pattern.CASE_INSENSITIVE)
                .matcher(value).replaceAll("");
        // on* 事件属性：onload= / onerror= / onclick= ...（带引号或不带引号的值都处理）
        value = Pattern.compile("\\son\\w+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", Pattern.CASE_INSENSITIVE)
                .matcher(value).replaceAll("");
        // href / src 里的 javascript: 伪协议
        value = Pattern.compile("(href|src)\\s*=\\s*(\"|')\\s*javascript:[^\"']*(\"|')", Pattern.CASE_INSENSITIVE)
                .matcher(value).replaceAll("$1=\"\"");
        return value;
    }

    /**
     * 提取正文里第一张图片的地址（借鉴 mblog 的 PreviewTextUtils.extractImage）。
     * 用在文章保存时：作者没传封面图，就自动拿正文首图顶上。
     */
    public static String extractFirstImage(String html) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        Matcher m = Pattern.compile("<img[^>]+src\\s*=\\s*(\"[^\"]+\"|'[^']+')", Pattern.CASE_INSENSITIVE)
                .matcher(html);
        if (m.find()) {
            String src = m.group(1);
            return src.substring(1, src.length() - 1);
        }
        return null;
    }

    /**
     * 无头像时用昵称首字生成的色块头像（返回 1~8 的色号）
     */
    public static int avatarColor(String nickname) {
        if (nickname == null || nickname.isEmpty()) {
            return 1;
        }
        int h = nickname.hashCode();
        return Math.abs(h % 8) + 1;
    }

    /**
     * 同上，直接返回样式类名，模板里少写一层判断
     */
    public static String avatarClass(String nickname) {
        return "av-" + avatarColor(nickname);
    }

    /**
     * 昵称首字，用作色块头像里的文字
     */
    public static String firstChar(String nickname) {
        if (nickname == null || nickname.trim().isEmpty()) {
            return "匿";
        }
        return nickname.trim().substring(0, 1).toUpperCase();
    }
}
