package com.miguang.blog.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.entity.Category;
import com.miguang.blog.entity.Comment;
import com.miguang.blog.entity.FriendLink;
import com.miguang.blog.entity.Message;
import com.miguang.blog.entity.Music;
import com.miguang.blog.entity.Photo;
import com.miguang.blog.entity.User;
import com.miguang.blog.mapper.BlogMapper;
import com.miguang.blog.mapper.CategoryMapper;
import com.miguang.blog.mapper.CommentMapper;
import com.miguang.blog.mapper.FriendLinkMapper;
import com.miguang.blog.mapper.MessageMapper;
import com.miguang.blog.mapper.MusicMapper;
import com.miguang.blog.mapper.PhotoMapper;
import com.miguang.blog.mapper.UserMapper;
import com.miguang.blog.service.impl.UserServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 演示数据初始化器。
 * <p>
 * 每张表都会先检查是否为空，只在空表时灌数据 —— 所以：
 * · 第一次启动：自动建好分类、12 篇文章、评论、留言、友链、照片、音乐
 * · 之后启动：什么都不做，你在后台加的内容不会被覆盖
 * <p>
 * 数据来源放在 resources/seed/seed.json，改内容不用动 Java 代码。
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Autowired private UserMapper userMapper;
    @Autowired private CategoryMapper categoryMapper;
    @Autowired private BlogMapper blogMapper;
    @Autowired private CommentMapper commentMapper;
    @Autowired private MessageMapper messageMapper;
    @Autowired private FriendLinkMapper friendLinkMapper;
    @Autowired private PhotoMapper photoMapper;
    @Autowired private MusicMapper musicMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) throws Exception {
        ensureSchemaColumns();

        JsonNode root;
        try (InputStream in = new ClassPathResource("seed/seed.json").getInputStream()) {
            root = new ObjectMapper().readTree(in);
        } catch (Exception e) {
            log.warn("没有找到 seed/seed.json，跳过演示数据初始化：{}", e.getMessage());
            return;
        }

        boolean firstBoot = userMapper.countAll() == 0;
        seedUser(root.path("user"));
        Map<String, Integer> categoryIds = seedCategories(root.path("categories"));
        seedBlogs(root.path("blogs"), categoryIds);
        seedComments(root.path("comments"));
        seedMessages(root.path("messages"));
        seedFriendLinks(root.path("friendLinks"));
        seedPhotos(root.path("photos"));
        seedMusic(root.path("music"));

        if (firstBoot) {
            log.info("演示数据初始化完成 —— 12 篇文章 + 评论 + 留言 + 友链 + 照片 + 音乐已就绪");
        }
    }

    /* ==================== 轻量列迁移 ==================== */

    /**
     * 给老库补新列：t_comment / t_message 的 is_read（后台未读徽标用）、
     * t_music 的 lyrics（歌词用）。
     * <p>
     * CREATE TABLE IF NOT EXISTS 对已存在的表不会加列，MySQL 5.7 又不支持
     * ALTER TABLE ADD COLUMN IF NOT EXISTS，所以这里直接试 ALTER，
     * 列已存在会抛"重复列"异常，吞掉即可 —— 对 H2 / MySQL 都适用。
     */
    private void ensureSchemaColumns() {
        ensureColumn("t_comment", "is_read", "TINYINT DEFAULT 0");
        ensureColumn("t_message", "is_read", "TINYINT DEFAULT 0");
        ensureColumn("t_music", "lyrics", "TEXT");
        ensureColumn("t_blog", "slug", "VARCHAR(100)");
        // 评论先审后显：老数据默认全部可见
        ensureColumn("t_comment", "visible", "TINYINT DEFAULT 1");
        // 文章密码访问（对齐 Halo 的文章加密）
        ensureColumn("t_blog", "password", "VARCHAR(64)");
        ensureColumn("t_blog", "publish_time", "DATETIME");
        ensureColumn("t_blog", "deleted", "TINYINT DEFAULT 0");
        ensureColumn("t_friend_link", "status", "TINYINT DEFAULT 1");
        ensureConfigTable();
        // 每日访问统计表（仪表盘"近 7 日访问趋势"用）
        try {
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS t_visit_daily ("
                    + "visit_day VARCHAR(10) PRIMARY KEY, "
                    + "pv BIGINT DEFAULT 0, "
                    + "uv BIGINT DEFAULT 0)");
        } catch (Exception e) {
            log.debug("t_visit_daily 已存在，跳过建表", e);
        }
        // slug 唯一索引：MySQL 不支持 CREATE INDEX IF NOT EXISTS，靠捕获异常幂等
        try {
            jdbcTemplate.execute("CREATE UNIQUE INDEX uk_blog_slug ON t_blog (slug)");
            log.info("已为 t_blog 补充唯一索引 uk_blog_slug");
        } catch (Exception e) {
            log.debug("uk_blog_slug 已存在，跳过迁移");
        }
    }

    /** 后台可编辑的运行时配置表（键值对） */
    private void ensureConfigTable() {
        try {
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS t_config ("
                    + "config_key VARCHAR(100) PRIMARY KEY, "
                    + "config_value VARCHAR(500))");
        } catch (Exception e) {
            log.debug("t_config 已存在，跳过建表", e);
        }
    }

    private void ensureColumn(String table, String column, String type) {
        try {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
            log.info("已为 {} 补充新列 {}", table, column);
        } catch (Exception e) {
            // 列已存在：正常情况，静默
            log.debug("{} 的列 {} 已存在，跳过迁移", table, column);
        }
    }

    /* ==================== 用户 ==================== */

    private void seedUser(JsonNode node) {
        if (userMapper.countAll() > 0 || node.isMissingNode()) {
            return;
        }
        User u = new User();
        u.setUsername(node.path("username").asText("admin"));
        // 存 BCrypt 加盐哈希，不落明文（历史 MD5 数据会在登录时自动升级）
        u.setPassword(UserServiceImpl.encode(node.path("password").asText("123456")));
        u.setNickname(node.path("nickname").asText("博主"));
        u.setAvatar(node.path("avatar").asText(""));
        u.setEmail(node.path("email").asText(""));
        u.setIntro(node.path("intro").asText(""));
        u.setRole(node.path("role").asText("admin"));
        u.setCreateTime(daysAgo(365));
        userMapper.insert(u);
        log.info("初始化管理员账号：{} / {}", u.getUsername(),
                node.path("password").asText("123456"));
    }

    /* ==================== 分类 ==================== */

    private Map<String, Integer> seedCategories(JsonNode arr) {
        Map<String, Integer> map = new HashMap<>();
        for (JsonNode c : arr) {
            Category exist = null;
            for (Category db : categoryMapper.selectAll()) {
                if (db.getName().equals(c.path("name").asText())) {
                    exist = db;
                    break;
                }
            }
            if (exist != null) {
                map.put(exist.getName(), exist.getId());
                continue;
            }
            Category cat = new Category();
            cat.setName(c.path("name").asText());
            cat.setIcon(c.path("icon").asText("📂"));
            cat.setSortOrder(c.path("sortOrder").asInt(0));
            cat.setCreateTime(daysAgo(300));
            categoryMapper.insert(cat);
            map.put(cat.getName(), cat.getId());
        }
        return map;
    }

    /* ==================== 博客 ==================== */

    private void seedBlogs(JsonNode arr, Map<String, Integer> categoryIds) {
        if (blogMapper.countAll(null) > 0) {
            return;
        }
        for (JsonNode n : arr) {
            Blog b = new Blog();
            b.setTitle(n.path("title").asText());
            b.setSummary(n.path("summary").asText(""));
            b.setContent(n.path("content").asText(""));
            b.setCover(n.path("cover").asText("/img/cover/01.jpg"));
            b.setCategoryId(categoryIds.get(n.path("category").asText()));
            b.setTags(n.path("tags").asText(""));
            b.setViews(n.path("views").asInt(0));
            b.setLikeCount(n.path("likeCount").asInt(0));
            b.setRecommend(n.path("recommend").asInt(0));
            b.setPublished(1);
            Date t = daysAgo(n.path("daysAgo").asInt(10));
            b.setCreateTime(t);
            b.setUpdateTime(t);
            blogMapper.insert(b);
        }
        log.info("已写入 {} 篇演示文章", arr.size());
    }

    /* ==================== 评论（含楼中楼） ==================== */

    private void seedComments(JsonNode arr) {
        if (commentMapper.countAll() > 0) {
            return;
        }
        int total = 0;
        for (JsonNode c : arr) {
            int blogIndex = c.path("blogIndex").asInt(-1);
            Integer blogId = blogIdByIndex(blogIndex);
            if (blogId == null) {
                continue;
            }
            Comment parent = new Comment();
            parent.setBlogId(blogId);
            parent.setParentId(0);
            parent.setNickname(c.path("nickname").asText("匿名网友"));
            parent.setEmail(c.path("email").asText(""));
            parent.setAvatar("");
            parent.setContent(c.path("content").asText(""));
            parent.setIsAdmin(0);
            parent.setCreateTime(daysAgo(c.path("daysAgo").asInt(5)));
            commentMapper.insert(parent);
            total++;

            // 楼中楼：按声明的顺序挂在上一条回复下面，形成对话感
            Integer lastParentId = parent.getId();
            for (JsonNode r : c.path("replies")) {
                Comment reply = new Comment();
                reply.setBlogId(blogId);
                reply.setParentId(lastParentId);
                reply.setNickname(r.path("nickname").asText("匿名网友"));
                reply.setEmail(r.path("email").asText(""));
                reply.setAvatar("");
                reply.setContent(r.path("content").asText(""));
                reply.setIsAdmin(r.path("isAdmin").asInt(0));
                reply.setCreateTime(daysAgo(r.path("daysAgo").asInt(3)));
                commentMapper.insert(reply);
                total++;
            }
        }
        log.info("已写入 {} 条演示评论（含楼中楼）", total);
    }

    /** 评论里用下标引用博客，这里按时间倒序取到真实 id */
    private Integer blogIdByIndex(int index) {
        java.util.List<Blog> all = blogMapper.selectTimeline();
        if (index < 0 || index >= all.size()) {
            return null;
        }
        return all.get(index).getId();
    }

    /* ==================== 留言 ==================== */

    private void seedMessages(JsonNode arr) {
        if (messageMapper.countAll() > 0) {
            return;
        }
        for (JsonNode m : arr) {
            Message parent = new Message();
            parent.setParentId(0);
            parent.setNickname(m.path("nickname").asText("匿名网友"));
            parent.setAvatar("");
            parent.setContent(m.path("content").asText(""));
            parent.setIsAdmin(0);
            parent.setCreateTime(daysAgo(m.path("daysAgo").asInt(10)));
            messageMapper.insert(parent);

            Integer lastParentId = parent.getId();
            for (JsonNode r : m.path("replies")) {
                Message reply = new Message();
                reply.setParentId(lastParentId);
                reply.setNickname(r.path("nickname").asText("匿名网友"));
                reply.setAvatar("");
                reply.setContent(r.path("content").asText(""));
                reply.setIsAdmin(r.path("isAdmin").asInt(0));
                reply.setCreateTime(daysAgo(r.path("daysAgo").asInt(8)));
                messageMapper.insert(reply);
            }
        }
        log.info("已写入 {} 条演示留言", arr.size());
    }

    /* ==================== 友链 ==================== */

    private void seedFriendLinks(JsonNode arr) {
        if (!friendLinkMapper.selectAll().isEmpty()) {
            return;
        }
        for (JsonNode n : arr) {
            FriendLink f = new FriendLink();
            f.setName(n.path("name").asText());
            f.setUrl(n.path("url").asText());
            f.setLogo(n.path("logo").asText(""));
            f.setDescription(n.path("description").asText(""));
            f.setSortOrder(n.path("sortOrder").asInt(0));
            f.setCreateTime(daysAgo(120));
            friendLinkMapper.insert(f);
        }
        log.info("已写入 {} 个友情链接", arr.size());
    }

    /* ==================== 照片墙 ==================== */

    private void seedPhotos(JsonNode arr) {
        if (photoMapper.countAll() > 0) {
            return;
        }
        for (JsonNode n : arr) {
            Photo p = new Photo();
            p.setTitle(n.path("title").asText(""));
            p.setUrl(n.path("url").asText());
            p.setDescription(n.path("description").asText(""));
            p.setPlace(n.path("place").asText(""));
            p.setShootTime(n.path("shootTime").asText(""));
            p.setSortOrder(n.path("sortOrder").asInt(0));
            p.setCreateTime(daysAgo(90));
            photoMapper.insert(p);
        }
        log.info("已写入 {} 张照片", arr.size());
    }

    /* ==================== 音乐 ==================== */

    private void seedMusic(JsonNode arr) {
        if (musicMapper.selectAll().isEmpty()) {
            for (JsonNode n : arr) {
                Music m = new Music();
                m.setTitle(n.path("title").asText());
                m.setArtist(n.path("artist").asText(""));
                m.setCover(n.path("cover").asText(""));
                m.setUrl(n.path("url").asText(""));
                m.setLyrics(n.path("lyrics").asText(""));
                m.setSortOrder(n.path("sortOrder").asInt(0));
                musicMapper.insert(m);
            }
            log.info("已写入 {} 首曲目", arr.size());
            return;
        }
        // 曲目已存在：歌词列是后加的，老数据按标题回填一次（只补空歌词的）
        java.util.Map<String, String> lyricMap = new HashMap<>();
        for (JsonNode n : arr) {
            String lyr = n.path("lyrics").asText("");
            if (!lyr.isEmpty()) {
                lyricMap.put(n.path("title").asText(), lyr);
            }
        }
        if (lyricMap.isEmpty()) {
            return;
        }
        int filled = 0;
        for (Music m : musicMapper.selectAll()) {
            String lyr = lyricMap.get(m.getTitle());
            if (lyr != null && (m.getLyrics() == null || m.getLyrics().trim().isEmpty())) {
                Music patch = new Music();
                patch.setId(m.getId());
                patch.setLyrics(lyr);
                musicMapper.update(patch);
                filled++;
            }
        }
        if (filled > 0) {
            log.info("已回填 {} 首曲目的歌词", filled);
        }
    }

    /* ==================== 工具 ==================== */

    /** n 天前的某个时刻（加随机小时，让时间轴不至于全挤在 0 点） */
    private Date daysAgo(int n) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -n);
        Random r = new Random(n * 31L);
        c.set(Calendar.HOUR_OF_DAY, 8 + r.nextInt(14));
        c.set(Calendar.MINUTE, r.nextInt(60));
        c.set(Calendar.SECOND, r.nextInt(60));
        return c.getTime();
    }
}
