package com.miguang.blog.controller.front;

import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.entity.Category;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * 站点分发与 SEO：RSS 订阅 + sitemap.xml。
 * <p>
 * 主流博客（Hexo / Halo / DjangoBlog 等）的标配 —— 有了它们，
 * 订阅器能拉到更新，搜索引擎能高效收录。
 */
@RestController
public class MiscController {

    private static final Random RANDOM = new Random();

    @Autowired
    private SiteProperties siteProperties;
    @Autowired
    private BlogService blogService;
    @Autowired
    private CategoryService categoryService;

    /**
     * 算术验证码（对齐 OneBlog 的 Kaptcha 思路，但不引第三方库）：
     * 出一道两位数加减法，答案存 session（一次性，用后即删），画成带干扰线的 PNG。
     * 10 秒限流挡不住耐心的脚本，验证码补上这第二道防线。
     */
    @GetMapping(value = "/api/captcha", produces = "image/png")
    public void captcha(HttpSession session, HttpServletResponse response) throws IOException {
        int a = RANDOM.nextInt(20) + 1;
        int b = RANDOM.nextInt(20) + 1;
        int answer;
        String text;
        if (RANDOM.nextBoolean()) {
            answer = a + b;
            text = a + " + " + b + " = ?";
        } else {
            if (a < b) { int t = a; a = b; b = t; }
            answer = a - b;
            text = a + " - " + b + " = ?";
        }
        session.setAttribute(com.miguang.blog.common.Constants.SESSION_CAPTCHA, answer);

        int w = 150, h = 46;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(252, 247, 232));
        g.fillRect(0, 0, w, h);
        // 干扰线
        for (int i = 0; i < 6; i++) {
            g.setColor(new Color(207, 147, 48, 60 + RANDOM.nextInt(60)));
            g.setStroke(new BasicStroke(1.4f));
            g.drawLine(RANDOM.nextInt(w), RANDOM.nextInt(h), RANDOM.nextInt(w), RANDOM.nextInt(h));
        }
        g.setColor(new Color(122, 90, 24));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        g.drawString(text, 14, 31);
        g.dispose();

        response.setContentType("image/png");
        response.setHeader("Cache-Control", "no-store, no-cache");
        ImageIO.write(img, "png", response.getOutputStream());
    }

    /**
     * RSS 2.0 订阅源：最新 20 篇已发布文章。
     * 走 Caffeine 缓存（10 分钟）：爬虫频繁抓也不至于每次都全表查询拼 XML。
     * key 写死 'rss'（request 不参与 key），单站部署无多域名问题。
     */
    @org.springframework.cache.annotation.Cacheable(cacheNames = com.miguang.blog.config.CacheConfig.SITE_STATS, key = "'rss'")
    @GetMapping(value = "/rss", produces = "application/rss+xml;charset=UTF-8")
    public String rss(HttpServletRequest request) {
        String base = baseUrl(request);
        SimpleDateFormat df = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z");
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<rss version=\"2.0\" xmlns:content=\"http://purl.org/rss/1.0/modules/content/\">\n<channel>\n");
        sb.append("  <title>").append(esc(siteProperties.getBlogName())).append("</title>\n");
        sb.append("  <link>").append(base).append("</link>\n");
        sb.append("  <description>").append(esc(siteProperties.getBlogSlogan())).append("</description>\n");
        sb.append("  <language>zh-CN</language>\n");

        List<Blog> blogs = blogService.listAll(1);
        if (blogs != null) {
            int count = 0;
            for (Blog b : blogs) {
                // 设了访问密码的文章不进 RSS：全文输出会把受保护内容泄露给订阅器
                if (b.getPassword() != null && !b.getPassword().trim().isEmpty()) {
                    continue;
                }
                if (count++ >= 20) {
                    break;
                }
                sb.append("  <item>\n");
                sb.append("    <title>").append(esc(b.getTitle())).append("</title>\n");
                sb.append("    <link>").append(base).append("/blog/").append(b.getId()).append("</link>\n");
                sb.append("    <guid>").append(base).append("/blog/").append(b.getId()).append("</guid>\n");
                sb.append("    <description>").append(esc(b.getSummary() == null ? "" : b.getSummary())).append("</description>\n");
                // 全文输出（content:encoded，Feed 阅读器内直接读全文，不用跳回网站）
                if (b.getContent() != null && !b.getContent().isEmpty()) {
                    sb.append("    <content:encoded><![CDATA[").append(cdataSafe(b.getContent())).append("]]></content:encoded>\n");
                }
                if (b.getCreateTime() != null) {
                    sb.append("    <pubDate>").append(df.format(b.getCreateTime())).append("</pubDate>\n");
                }
                sb.append("  </item>\n");
            }
        }
        sb.append("</channel>\n</rss>");
        return sb.toString();
    }

    /**
     * 写作热力图数据（GitHub contributions 风格，关于页用）：
     * 今年已发布文章按天聚合计数，走 Caffeine 缓存。
     */
    @GetMapping("/api/writing-heatmap")
    public com.miguang.blog.common.Result<java.util.Map<String, Integer>> writingHeatmap() {
        return com.miguang.blog.common.Result.ok(blogService.heatmap());
    }

    /**
     * robots.txt 动态输出：sitemap 行必须是绝对 URL（协议要求，相对路径会被
     * 搜索引擎忽略），静态文件拿不到请求域名，所以挪到这里按请求拼。
     */
    @GetMapping(value = "/robots.txt", produces = "text/plain;charset=UTF-8")
    public String robots(HttpServletRequest request) {
        return "User-agent: *\n"
                + "Allow: /\n"
                + "Disallow: /admin/\n"
                + "Disallow: /api/\n"
                + "\n"
                + "Sitemap: " + baseUrl(request) + "/sitemap.xml\n";
    }

    /** sitemap：首页 + 分类 + 标签页 + 全部文章页（同 RSS，10 分钟缓存） */
    @org.springframework.cache.annotation.Cacheable(cacheNames = com.miguang.blog.config.CacheConfig.SITE_STATS, key = "'sitemap'")
    @GetMapping(value = "/sitemap.xml", produces = "application/xml;charset=UTF-8")
    public String sitemap(HttpServletRequest request) {
        String base = baseUrl(request);
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

        String today = df.format(new Date());
        addUrl(sb, base + "/", today, "1.0");
        for (String p : new String[]{"/categories", "/tags", "/timeline", "/photos", "/music", "/message", "/friends", "/about"}) {
            addUrl(sb, base + p, today, "0.8");
        }
        for (Category c : categoryService.listAll()) {
            addUrl(sb, base + "/category/" + c.getId(), today, "0.7");
        }
        for (Blog b : blogService.listAll(1)) {
            String last = b.getUpdateTime() != null ? df.format(b.getUpdateTime())
                    : (b.getCreateTime() != null ? df.format(b.getCreateTime()) : today);
            // 优先给搜索引擎漂亮链接（/post/{slug}），没配 slug 的文章回退 /blog/{id}
            String loc = (b.getSlug() != null && !b.getSlug().isEmpty())
                    ? base + "/post/" + b.getSlug()
                    : base + "/blog/" + b.getId();
            addUrl(sb, loc, last, "0.9");
        }
        sb.append("</urlset>");
        return sb.toString();
    }

    private void addUrl(StringBuilder sb, String loc, String lastmod, String priority) {
        sb.append("<url><loc>").append(esc(loc)).append("</loc><lastmod>").append(lastmod)
                .append("</lastmod><priority>").append(priority).append("</priority></url>\n");
    }

    private String baseUrl(HttpServletRequest request) {
        String scheme = "http".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"))
                ? "http" : request.getScheme();
        return scheme + "://" + request.getServerName()
                + (request.getServerPort() == 80 || request.getServerPort() == 443 ? "" : ":" + request.getServerPort());
    }

    /** XML 转义：rss/sitemap 都是纯文本输出，别让标题里的特殊字符毁掉整个文件 */
    private String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /** CDATA 内容安全化：正文里出现 "]]>" 会提前闭合 CDATA 段，拆开它 */
    private String cdataSafe(String s) {
        return s.replace("]]>", "]]]]><![CDATA[>");
    }
}
