-- ============================================================
--  觅光 · 个人博客系统  MySQL 建表脚本
--
--  为什么不用 db/schema.sql？
--  那份是给 H2 用的，里面用了 `CREATE INDEX IF NOT EXISTS`，
--  MySQL 5.7 不支持这个语法（那是 MariaDB 的扩展），会直接报错。
--  所以 MySQL 走这份：索引内联在 CREATE TABLE 里，5.7 / 8.0 都能跑。
--
--  全部 CREATE TABLE IF NOT EXISTS，可重复执行，不会清数据。
--  数据库本身需要先手动建好（见 sql/miguang_mysql.sql）。
-- ============================================================

-- ---------- 1. 用户表（后台管理员 + 评论者身份） ----------
CREATE TABLE IF NOT EXISTS t_user (
    id          INT AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL COMMENT '登录账号',
    password    VARCHAR(128) NOT NULL COMMENT '密码（BCrypt 加盐哈希）',
    nickname    VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    avatar      VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
    email       VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    intro       VARCHAR(500) DEFAULT NULL COMMENT '个人简介',
    role        VARCHAR(20)  DEFAULT 'admin' COMMENT '角色',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- ---------- 2. 分类表 ----------
CREATE TABLE IF NOT EXISTS t_category (
    id          INT AUTO_INCREMENT,
    name        VARCHAR(50) NOT NULL COMMENT '分类名称',
    icon        VARCHAR(50) DEFAULT NULL COMMENT '图标（emoji）',
    sort_order  INT         DEFAULT 0 COMMENT '排序，越小越靠前',
    create_time DATETIME    DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_sort (sort_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '博客分类表';

-- ---------- 3. 博客表 ----------
CREATE TABLE IF NOT EXISTS t_blog (
    id          INT AUTO_INCREMENT,
    title       VARCHAR(200) NOT NULL COMMENT '标题',
    slug        VARCHAR(100) DEFAULT NULL COMMENT '自定义链接（/post/{slug}），空则走 /blog/{id}',
    summary     VARCHAR(500) DEFAULT NULL COMMENT '摘要',
    content     LONGTEXT     COMMENT '正文',
    cover       VARCHAR(255) DEFAULT NULL COMMENT '封面图地址',
    category_id INT          DEFAULT NULL COMMENT '所属分类',
    tags        VARCHAR(200) DEFAULT NULL COMMENT '标签，英文逗号分隔',
    views       INT          DEFAULT 0 COMMENT '阅读量',
    like_count  INT          DEFAULT 0 COMMENT '点赞数',
    recommend   TINYINT      DEFAULT 0 COMMENT '是否推荐：1是 0否',
    published   TINYINT      DEFAULT 1 COMMENT '状态：1已发布 0草稿',
    password    VARCHAR(64)  DEFAULT NULL COMMENT '访问密码：非空则访客需验证后阅读（对齐 Halo 文章加密）',
    publish_time DATETIME    DEFAULT NULL COMMENT '定时发布时间：到点由定时任务自动发布',
    deleted     TINYINT      DEFAULT 0 COMMENT '回收站：1已删除可恢复 0正常',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME     DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_blog_category (category_id),
    KEY idx_blog_time (create_time),
    KEY idx_blog_published (published),
    UNIQUE KEY uk_blog_slug (slug)          -- /post/{slug} 唯一性兜底；NULL 不受约束，允许多篇无 slug
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '博客文章表';

-- ---------- 4. 博客评论表（parent_id 自关联实现楼中楼） ----------
CREATE TABLE IF NOT EXISTS t_comment (
    id          INT AUTO_INCREMENT,
    blog_id     INT           NOT NULL COMMENT '所属博客',
    parent_id   INT           DEFAULT 0 COMMENT '父评论id，0为顶层',
    nickname    VARCHAR(50)   DEFAULT NULL COMMENT '昵称',
    email       VARCHAR(100)  DEFAULT NULL COMMENT '邮箱',
    avatar      VARCHAR(255)  DEFAULT NULL COMMENT '头像',
    content     VARCHAR(1000) DEFAULT NULL COMMENT '评论内容',
    is_admin    TINYINT       DEFAULT 0 COMMENT '是否博主：1是 0否',
    is_read     TINYINT       DEFAULT 0 COMMENT '是否已读：1是 0否（后台未读徽标用）',
    visible     TINYINT       DEFAULT 1 COMMENT '可见性：1已通过审核 0待审核（评论先审后显用）',
    create_time DATETIME      DEFAULT NULL COMMENT '评论时间',
    PRIMARY KEY (id),
    KEY idx_comment_blog (blog_id),
    KEY idx_comment_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '博客评论表';

-- ---------- 5. 留言板表（同样支持楼中楼） ----------
CREATE TABLE IF NOT EXISTS t_message (
    id          INT AUTO_INCREMENT,
    parent_id   INT           DEFAULT 0 COMMENT '父留言id，0为顶层',
    nickname    VARCHAR(50)   DEFAULT NULL COMMENT '昵称',
    avatar      VARCHAR(255)  DEFAULT NULL COMMENT '头像',
    content     VARCHAR(1000) DEFAULT NULL COMMENT '留言内容',
    is_admin    TINYINT       DEFAULT 0 COMMENT '是否博主：1是 0否',
    is_read     TINYINT       DEFAULT 0 COMMENT '是否已读：1是 0否（后台未读徽标用）',
    create_time DATETIME      DEFAULT NULL COMMENT '留言时间',
    PRIMARY KEY (id),
    KEY idx_message_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '留言板表';

-- ---------- 6. 友情链接表 ----------
CREATE TABLE IF NOT EXISTS t_friend_link (
    id          INT AUTO_INCREMENT,
    name        VARCHAR(50)  NOT NULL COMMENT '站点名称',
    url         VARCHAR(255) DEFAULT NULL COMMENT '站点地址',
    logo        VARCHAR(255) DEFAULT NULL COMMENT '头像 / Logo',
    description VARCHAR(200) DEFAULT NULL COMMENT '站点描述',
    sort_order  INT          DEFAULT 0 COMMENT '排序',
    status      TINYINT      DEFAULT 1 COMMENT '状态：1上架 0待审核（访客在线申请）',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '友情链接表';

-- ---------- 7. 照片墙 ----------
CREATE TABLE IF NOT EXISTS t_photo (
    id          INT AUTO_INCREMENT,
    title       VARCHAR(100) DEFAULT NULL COMMENT '标题',
    url         VARCHAR(255) NOT NULL COMMENT '图片地址',
    description VARCHAR(300) DEFAULT NULL COMMENT '描述',
    place       VARCHAR(100) DEFAULT NULL COMMENT '拍摄地点',
    shoot_time  VARCHAR(30)  DEFAULT NULL COMMENT '拍摄时间',
    sort_order  INT          DEFAULT 0 COMMENT '排序',
    status      TINYINT      DEFAULT 1 COMMENT '状态：1上架 0待审核（访客在线申请）',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '照片墙表';

-- ---------- 8. 音乐盒 ----------
CREATE TABLE IF NOT EXISTS t_music (
    id         INT AUTO_INCREMENT,
    title      VARCHAR(100) DEFAULT NULL COMMENT '曲名',
    artist     VARCHAR(100) DEFAULT NULL COMMENT '歌手 / 作者',
    cover      VARCHAR(255) DEFAULT NULL COMMENT '封面',
    url        VARCHAR(255) DEFAULT NULL COMMENT '音频地址',
    lyrics     TEXT          COMMENT '歌词，LRC 格式（[mm:ss.xx]歌词行）',
    sort_order INT          DEFAULT 0 COMMENT '排序',
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '音乐盒表';


-- ----------------------------
-- 站点运行时配置（后台可编辑）
-- ----------------------------
CREATE TABLE IF NOT EXISTS t_config (
    config_key   VARCHAR(100) NOT NULL PRIMARY KEY COMMENT '配置键',
    config_value VARCHAR(500)             COMMENT '配置值'
) COMMENT '站点运行时配置';
