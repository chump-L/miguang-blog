package com.miguang.blog.service;

import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.entity.Blog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 无封面文章的 OG 分享卡自动生成（对齐 Hexo 博客的 og:image 兜底）：
 * 文章没传封面时，用 Graphics2D 画一张 1200x630 的标题卡片，
 * 社交平台（微信 / Telegram / Twitter）分享时就有像样的缩略图。
 * 生成结果缓存在 {上传目录}/og/blog-{id}.png，存在即复用，不重复渲染。
 */
@Service
public class OgCardService {

    private static final Logger log = LoggerFactory.getLogger(OgCardService.class);

    private static final int W = 1200;
    private static final int H = 630;

    @Autowired
    private ConfigService configService;
    @Autowired
    private SiteProperties siteProperties;

    /**
     * 取文章分享卡：优先复用已生成的文件；没有则现场画一张。
     *
     * @return 可直接用于 og:image 的相对路径（/upload/og/...），失败返回 null（不阻塞页面渲染）
     */
    public String generate(Blog blog) {
        if (blog == null || blog.getId() == null) {
            return null;
        }
        String relPath = "/upload/og/blog-" + blog.getId() + ".png";
        File file = new File(configService.getUploadPath(), "og/blog-" + blog.getId() + ".png");
        if (file.isFile() && file.length() > 0) {
            return relPath;
        }
        try {
            File dir = file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return null;
            }
            ImageIO.write(draw(blog), "png", file);
            log.info("OG 分享卡已生成：{}", file.getAbsolutePath());
            return relPath;
        } catch (Exception e) {
            // 生成失败只影响社交卡片，别影响正常浏览
            log.warn("OG 分享卡生成失败（文章 {}）：{}", blog.getId(), e.getMessage());
            return null;
        }
    }

    private BufferedImage draw(Blog blog) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 米金色渐变底，与站点主题色一致
        g.setPaint(new GradientPaint(0, 0, new Color(0xFD, 0xFA, 0xF0), W, H, new Color(0xF3, 0xE2, 0xBC)));
        g.fillRect(0, 0, W, H);

        // 右上角装饰圆（半透明金）
        g.setColor(new Color(0xCF, 0x93, 0x30, 36));
        g.fillOval(920, -160, 460, 460);
        g.fillOval(1060, 60, 220, 220);
        g.setColor(new Color(0xCF, 0x93, 0x30, 60));
        g.setStroke(new java.awt.BasicStroke(3f));
        g.drawOval(920, -160, 460, 460);

        // 顶部：站点名
        g.setColor(new Color(0x8A, 0x66, 0x1E));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
        g.drawString(safe(siteProperties.getBlogName()), 80, 96);
        g.setColor(new Color(0xCF, 0x93, 0x30));
        g.fillRect(80, 122, 72, 6);

        // 中部：文章标题（自动换行，最多 3 行，超出加省略号）
        g.setColor(new Color(0x3A, 0x32, 0x22));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 64));
        String[] lines = wrap(g, safe(blog.getTitle()), 1040, 3);
        int y = 250;
        for (String line : lines) {
            if (line != null) {
                g.drawString(line, 80, y);
            }
            y += 92;
        }

        // 底部：作者 + 日期
        g.setColor(new Color(0x8A, 0x66, 0x1E));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 30));
        String date = blog.getCreateTime() != null
                ? new SimpleDateFormat("yyyy-MM-dd").format(blog.getCreateTime()) : "";
        g.drawString(safe(siteProperties.getAuthor()) + "  ·  " + date, 80, H - 72);
        g.dispose();
        return img;
    }

    /**
     * 按像素宽度断行：中文可逐字断；连续的英文字母/数字视为一个单词不拆开，
     * 超宽时回退到最近的空格或中英文边界；maxLines 用尽后剩余文字换成 …
     */
    private String[] wrap(Graphics2D g, String text, int maxWidth, int maxLines) {
        FontMetrics fm = g.getFontMetrics();
        String[] out = new String[maxLines];
        int start = 0, line = 0, lastBreak = -1;
        for (int i = 1; i <= text.length(); i++) {
            if (i < text.length() && isWord(text.charAt(i - 1)) && isWord(text.charAt(i))) {
                continue;   // 单词中间不允许断
            }
            lastBreak = i;
            if (fm.stringWidth(text.substring(start, i)) <= maxWidth) {
                continue;
            }
            // 这一段超宽了：回退到最近的合法断点
            int cut = (lastBreak > start && lastBreak < i) ? lastBreak : i;   // 无断点则硬断
            if (line == maxLines - 1) {
                out[line] = text.substring(start, Math.min(cut, text.length())) + "…";
                return out;
            }
            out[line++] = text.substring(start, cut);
            start = cut;
        }
        if (line < maxLines && start < text.length()) {
            out[line] = text.substring(start);
        }
        return out;
    }

    /** 英文字母或数字（单词字符，中间不可断行） */
    private boolean isWord(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    private String safe(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }
}
