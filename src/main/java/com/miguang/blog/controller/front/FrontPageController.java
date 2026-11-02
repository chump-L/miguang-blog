package com.miguang.blog.controller.front;

import com.miguang.blog.common.Constants;
import com.miguang.blog.common.BlogException;
import com.miguang.blog.common.PageResult;
import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.entity.User;
import com.miguang.blog.entity.Category;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.CategoryService;
import com.miguang.blog.service.CommentService;
import com.miguang.blog.service.FriendLinkService;
import com.miguang.blog.service.MessageService;
import com.miguang.blog.service.MusicService;
import com.miguang.blog.service.PhotoService;
import com.miguang.blog.vo.ArchiveVo;
import com.miguang.blog.vo.TagVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 前台页面控制器（服务端渲染，Thymeleaf 直接吐 HTML）
 */
@Controller
public class FrontPageController {

    /** 文章密码防爆破：连错上限与锁定时长（BCrypt 已足够慢，这是第二道闸） */
    private static final int PW_MAX_FAILS = 5;
    private static final long PW_LOCK_MS = 10 * 60 * 1000L;

    /** BCrypt 编码器：线程安全，全局共用一个实例 */
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    /** 过期文章提醒阈值：距最后更新超过这个天数就在正文上方提示（对齐 Butterfly 主题的时效性提示） */
    private static final long EXPIRE_DAYS = 180;

    @Autowired
    private BlogService blogService;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private CommentService commentService;
    @Autowired
    private MessageService messageService;
    @Autowired
    private FriendLinkService friendLinkService;
    @Autowired
    private PhotoService photoService;
    @Autowired
    private MusicService musicService;
    @Autowired
    private SiteProperties siteProperties;
    @Autowired
    private com.miguang.blog.service.OgCardService ogCardService;

    /**
     * 首页：博客分页 + 关键字搜索 + 最热推荐
     */
    @GetMapping({"/", "/index"})
    public String index(@RequestParam(defaultValue = "1") Integer page,
                        @RequestParam(required = false) String keyword,
                        @RequestParam(defaultValue = "new") String orderBy,
                        Model model) {
        int size = siteProperties.getPageSize();
        PageResult<Blog> pageResult = blogService.page(page, size, capKeyword(keyword), null, null, null, 1, orderBy);

        model.addAttribute("pageResult", pageResult);
        model.addAttribute("keyword", capKeyword(keyword));
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("hotList", blogService.hot(5));
        model.addAttribute("recommendList", blogService.recommend(3));
        model.addAttribute("tagCloud", blogService.tagCloud());
        model.addAttribute("recentComments", commentService.recent(5));
        return "index";
    }

    /**
     * 博客详情页：正文 + 楼中楼评论 + 上下篇。
     * 设了访问密码的文章（对齐 Halo 的文章加密）：访客先见密码页，
     * 输对后本会话内直接放行；管理员登录状态自动跳过。
     */
    @GetMapping("/blog/{id}")
    public String detail(@PathVariable Integer id, Model model, HttpServletRequest request) {
        Blog blog = blogService.getById(id);
        if (blog == null || (blog.getDeleted() != null && blog.getDeleted() == 1)) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        if (needPassword(request, blog)) {
            return renderPasswordPage(id, "/blog/" + id, model);
        }
        return renderDetail(openOnce(request, id), model);
    }

    /**
     * 自定义链接详情页：/post/{slug}，对齐 Halo / Hexo 的漂亮链接风格
     */
    @GetMapping("/post/{slug}")
    public String detailBySlug(@PathVariable String slug, Model model, HttpServletRequest request) {
        Blog blog = blogService.getBySlug(slug);
        if (blog == null) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        if (needPassword(request, blog)) {
            return renderPasswordPage(blog.getId(), "/post/" + slug, model);
        }
        return renderDetail(openOnce(request, blog.getId()), model);
    }

    /**
     * 密码验证（普通表单 POST，前台路径不做 CSRF 要求）：输对就把文章 id 记进会话白名单。
     * 错误时重定向回密码页并带提示，不在 URL 上暴露任何文章内容。
     *
     * 安全设计：
     * · 同一会话对同一篇文章连错 5 次锁定 10 分钟——攻击者高频爆破必须换会话，
     *   换会话成本远高于正常人输错 5 次；正常用户等 10 分钟即可再试；
     * · 密码存 BCrypt 哈希（对齐 Halo 的文章加密），历史明文数据验证通过后懒迁移。
     */
    @PostMapping("/blog/password")
    public String verifyPassword(@RequestParam Integer id,
                                 @RequestParam String password,
                                 @RequestParam String back,
                                 HttpServletRequest request) {
        Blog blog = blogService.getById(id);
        if (blog == null) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        HttpSession session = request.getSession();
        long now = System.currentTimeMillis();

        // 锁定检查：锁定期内直接弹回，连试错的机会都不给
        @SuppressWarnings("unchecked")
        Map<Integer, Long> locks = (Map<Integer, Long>) session.getAttribute(Constants.SESSION_PW_LOCKS);
        if (locks != null) {
            Long until = locks.get(id);
            if (until != null && until > now) {
                return "redirect:/blog/" + id + "?pw=locked";
            }
        }

        String expect = blog.getPassword() == null ? "" : blog.getPassword().trim();
        String input = password == null ? "" : password.trim();
        boolean ok = false;
        if (!expect.isEmpty() && !input.isEmpty()) {
            if (expect.startsWith("$2")) {
                ok = BCRYPT.matches(input, expect);
            } else {
                // 老数据的明文密码：验证通过后懒迁移为 BCrypt 哈希，只发生这一次
                ok = expect.equals(input);
                if (ok) {
                    blogService.updatePassword(id, BCRYPT.encode(input));
                }
            }
        }

        if (ok) {
            // 成功：解锁白名单 + 清空失败计数
            @SuppressWarnings("unchecked")
            Set<Integer> unlocked = (Set<Integer>) session.getAttribute(Constants.SESSION_UNLOCKED_BLOGS);
            if (unlocked == null) {
                unlocked = new HashSet<>();
                session.setAttribute(Constants.SESSION_UNLOCKED_BLOGS, unlocked);
            }
            unlocked.add(id);
            @SuppressWarnings("unchecked")
            Map<Integer, Integer> fails = (Map<Integer, Integer>) session.getAttribute(Constants.SESSION_PW_FAILS);
            if (fails != null) {
                fails.remove(id);
            }
            return "redirect:" + (back != null && back.startsWith("/") ? back : "/blog/" + id);
        }

        // 失败：计数，达到上限则锁定 10 分钟
        @SuppressWarnings("unchecked")
        Map<Integer, Integer> fails = (Map<Integer, Integer>) session.getAttribute(Constants.SESSION_PW_FAILS);
        if (fails == null) {
            fails = new HashMap<>();
            session.setAttribute(Constants.SESSION_PW_FAILS, fails);
        }
        int n = fails.containsKey(id) ? fails.get(id) + 1 : 1;
        if (n >= PW_MAX_FAILS) {
            if (locks == null) {
                locks = new HashMap<>();
                session.setAttribute(Constants.SESSION_PW_LOCKS, locks);
            }
            locks.put(id, now + PW_LOCK_MS);
            fails.remove(id);
            return "redirect:/blog/" + id + "?pw=locked";
        }
        fails.put(id, n);
        return "redirect:/blog/" + id + "?pw=error";
    }

    /** 是否需要密码：设了密码 + 访客身份 + 本会话没验证过 */
    @SuppressWarnings("unchecked")
    private boolean needPassword(HttpServletRequest request, Blog blog) {
        if (blog == null) {
            return false;
        }
        String pw = blog.getPassword();
        if (pw == null || pw.trim().isEmpty()) {
            return false;
        }
        if (request.getSession().getAttribute(Constants.SESSION_USER) instanceof User) {
            return false;   // 管理员预览免密
        }
        Set<Integer> unlocked = (Set<Integer>) request.getSession().getAttribute(Constants.SESSION_UNLOCKED_BLOGS);
        return unlocked == null || !unlocked.contains(blog.getId());
    }

    private String renderPasswordPage(Integer id, String back, Model model) {
        Blog blog = blogService.getById(id);
        model.addAttribute("pwBlog", blog);
        model.addAttribute("pwBack", back);
        // 密码页没有正文，别让 SEO 元信息带出文章摘要
        model.addAttribute("pageDescription", siteProperties.getBlogSlogan());
        return "blog-password";
    }

    /**
     * 打开详情页（带阅读量去重）：同一会话对同一篇文章只计一次阅读，
     * 反复刷新不再刷阅读量（对齐主流博客做法）。
     * 另含草稿箱语义（对齐 Halo）：未发布文章只有登录管理员可见，访客一律 404。
     */
    @SuppressWarnings("unchecked")
    private Blog openOnce(HttpServletRequest request, Integer id) {
        HttpSession session = request.getSession();
        Set<Integer> viewed = (Set<Integer>) session.getAttribute(Constants.SESSION_VIEWED_BLOGS);
        Blog blog = (viewed != null && viewed.contains(id))
                ? blogService.getById(id)          // 不再 +1，但要正常渲染
                : openAndMark(session, viewed, id);
        // 草稿：仅登录管理员可见，访客当作不存在（防止草稿通过直链泄露）
        if (blog.getPublished() != null && blog.getPublished() == 0
                && !(session.getAttribute(Constants.SESSION_USER) instanceof User)) {
            throw new BlogException(404, "这篇博客不存在或已被删除");
        }
        return blog;
    }

    @SuppressWarnings("unchecked")
    private Blog openAndMark(HttpSession session, Set<Integer> viewed, Integer id) {
        if (viewed == null) {
            viewed = new HashSet<>();
            session.setAttribute(Constants.SESSION_VIEWED_BLOGS, viewed);
        }
        viewed.add(id);
        return blogService.open(id);
    }

    private String renderDetail(Blog blog, Model model) {
        Integer id = blog.getId();
        List<com.miguang.blog.entity.Comment> comments = commentService.listTree(id);

        // 字数/阅读时长只算一次（模板 meta 两处 + JSON-LD 共 3 处要用，
        // 否则每处都对全文重新扫描一遍）
        int wordCount = com.miguang.blog.common.TimeUtils.wordCount(blog.getContent());
        String readTime = com.miguang.blog.common.TimeUtils.readTime(blog.getContent());

        model.addAttribute("blog", blog);
        model.addAttribute("category", blog.getCategoryId() == null ? null : categoryService.getById(blog.getCategoryId()));
        model.addAttribute("comments", comments);
        model.addAttribute("commentTotal", comments.size());
        model.addAttribute("prev", blogService.prev(id));
        model.addAttribute("next", blogService.next(id));
        model.addAttribute("relatedList", blogService.page(1, 4, null, blog.getCategoryId(), null, null, 1, "new").getList());
        model.addAttribute("wordCount", wordCount);
        model.addAttribute("readTime", readTime);
        // SEO：详情页用自己的摘要 / article 类型，其他页面回落到站点 slogan
        String desc = blog.getSummary();
        if (desc == null || desc.trim().isEmpty()) {
            desc = siteProperties.getBlogSlogan();
        }
        model.addAttribute("pageDescription", desc);
        model.addAttribute("pageOgType", "article");
        // 过期文章提醒：距最后更新超过 180 天时给访客一个时效性提示
        Date ref = blog.getUpdateTime() != null ? blog.getUpdateTime() : blog.getCreateTime();
        if (ref != null) {
            long days = (System.currentTimeMillis() - ref.getTime()) / 86400000L;
            if (days >= EXPIRE_DAYS) {
                model.addAttribute("expiredDays", days);
            }
        }
        // 配置了对外域名才输出 og:url / og:image / canonical（社交分享卡片需要绝对地址）
        String siteUrl = siteProperties.getSiteUrl();
        if (siteUrl != null && !siteUrl.trim().isEmpty()) {
            String slug = blog.getSlug();
            String pagePath = (slug != null && !slug.trim().isEmpty()) ? "/post/" + slug : "/blog/" + id;
            model.addAttribute("pageUrl", pagePath);
            // og:image：优先文章封面；没传封面的文章用 Graphics2D 现画一张标题分享卡（Hexo 式兜底）
            String ogImage = (blog.getCover() != null && !blog.getCover().trim().isEmpty())
                    ? blog.getCover() : ogCardService.generate(blog);
            if (ogImage != null) {
                model.addAttribute("pageOgImage", ogImage);
            }
            // JSON-LD 结构化数据（schema.org Article，Google/Bing 富摘要加分项）
            model.addAttribute("jsonLd", buildJsonLd(blog, desc, siteUrl, pagePath, ogImage, wordCount));
        }
        return "blog-detail";
    }

    /** schema.org Article 结构化数据，controller 里拼好串避免模板转义踩坑 */
    private String buildJsonLd(Blog blog, String description, String siteUrl, String pagePath, String ogImage, int wordCount) {
        java.util.Map<String, Object> ld = new java.util.LinkedHashMap<>();
        ld.put("@context", "https://schema.org");
        ld.put("@type", "BlogPosting");
        ld.put("headline", blog.getTitle());
        if (description != null) {
            ld.put("description", description);
        }
        ld.put("mainEntityOfPage", siteUrl.replaceAll("/+$", "") + pagePath);
        if (blog.getCreateTime() != null) {
            ld.put("datePublished", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX").format(blog.getCreateTime()));
        }
        Date ref = blog.getUpdateTime() != null ? blog.getUpdateTime() : blog.getCreateTime();
        if (ref != null) {
            ld.put("dateModified", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX").format(ref));
        }
        if (blog.getCover() != null && !blog.getCover().trim().isEmpty()) {
            ld.put("image", blog.getCover());
        } else if (ogImage != null) {
            ld.put("image", siteUrl.replaceAll("/+$", "") + ogImage);
        }
        java.util.Map<String, Object> author = new java.util.LinkedHashMap<>();
        author.put("@type", "Person");
        author.put("name", siteProperties.getAuthor());
        ld.put("author", author);
        java.util.Map<String, Object> site = new java.util.LinkedHashMap<>();
        site.put("@type", "Blog");
        site.put("name", siteProperties.getBlogName());
        ld.put("isPartOf", site);
        ld.put("wordCount", wordCount);
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(ld);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 搜索页：与首页同一套渲染，单独留一个 /search 入口（表单 / 外链都能用）
     */
    @GetMapping("/search")
    public String search(@RequestParam(required = false) String keyword,
                         @RequestParam(defaultValue = "1") Integer page,
                         @RequestParam(defaultValue = "new") String orderBy,
                         Model model) {
        PageResult<Blog> pageResult = blogService.page(page, siteProperties.getPageSize(),
                capKeyword(keyword), null, null, null, 1, orderBy);
        model.addAttribute("pageResult", pageResult);
        model.addAttribute("keyword", capKeyword(keyword));
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("hotList", blogService.hot(5));
        model.addAttribute("recommendList", blogService.recommend(3));
        model.addAttribute("tagCloud", blogService.tagCloud());
        model.addAttribute("recentComments", commentService.recent(5));
        return "search";
    }

    /** 搜索关键词截断到 50 字：防超长字符串直通 LIKE 全表扫描打慢 DB */
    private String capKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String k = keyword.trim();
        return k.length() > 50 ? k.substring(0, 50) : k;
    }

    /**
     * 分类总览
     */
    @GetMapping("/categories")
    public String categories(Model model) {
        List<Category> list = categoryService.listAll();
        model.addAttribute("categories", list);
        model.addAttribute("totalBlog", blogService.listAll(1).size());
        return "categories";
    }

    /**
     * 单个分类下的博客
     */
    @GetMapping("/category/{id}")
    public String category(@PathVariable Integer id,
                           @RequestParam(defaultValue = "1") Integer page,
                           Model model) {
        Category category = categoryService.getById(id);
        PageResult<Blog> pageResult = blogService.page(page, siteProperties.getPageSize(),
                null, id, null, null, 1, "new");
        model.addAttribute("category", category);
        model.addAttribute("pageResult", pageResult);
        return "category";
    }

    /**
     * 标签云 / 按标签筛选
     */
    @GetMapping("/tags")
    public String tags(@RequestParam(required = false) String tag,
                       @RequestParam(defaultValue = "1") Integer page,
                       Model model) {
        model.addAttribute("tagCloud", blogService.tagCloud());
        model.addAttribute("currentTag", tag);
        if (tag != null && !tag.trim().isEmpty()) {
            PageResult<Blog> pageResult = blogService.page(page, siteProperties.getPageSize(),
                    null, null, tag, null, 1, "new");
            model.addAttribute("pageResult", pageResult);
        }
        return "tags";
    }

    /**
     * 时间轴
     */
    @GetMapping("/timeline")
    public String timeline(Model model) {
        List<ArchiveVo> archives = blogService.archive();
        model.addAttribute("archives", archives);
        int total = 0;
        for (ArchiveVo a : archives) {
            total += a.getCount();
        }
        model.addAttribute("total", total);
        return "timeline";
    }

    /**
     * 照片墙
     */
    @GetMapping("/photos")
    public String photos(Model model) {
        model.addAttribute("photos", photoService.listAll());
        return "photos";
    }

    /**
     * 音乐盒
     */
    @GetMapping("/music")
    public String music(Model model) {
        model.addAttribute("playlist", musicService.listAll());
        return "music";
    }

    /**
     * 留言板
     */
    @GetMapping("/message")
    public String message(Model model) {
        model.addAttribute("messages", messageService.listTree());
        model.addAttribute("messageTotal", messageService.countAll());
        return "message";
    }

    /**
     * 友情链接：只展示已上架的（访客申请的待审链接不可见）
     */
    @GetMapping("/friends")
    public String friends(Model model) {
        model.addAttribute("links", friendLinkService.listVisible());
        return "friends";
    }

    /**
     * 关于我
     */
    @GetMapping("/about")
    public String about(Model model) {
        model.addAttribute("totalBlog", blogService.listAll(1).size());
        model.addAttribute("tagCloud", blogService.tagCloud());
        return "about";
    }
}
