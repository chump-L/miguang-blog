-- ============================================================
--  觅光 · 个人博客系统  建表脚本（H2 / MySQL 通用，均走 MySQL 兼容语法）
--  说明：全部使用 CREATE TABLE IF NOT EXISTS，可重复执行
-- ============================================================

-- ---------- 1. 用户表（后台管理员 + 评论者身份） ----------
CREATE TABLE IF NOT EXISTS t_user (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    username    VARCHAR(50)  NOT NULL,
    password    VARCHAR(128) NOT NULL,
    nickname    VARCHAR(50),
    avatar      VARCHAR(255),
    email       VARCHAR(100),
    intro       VARCHAR(500),
    role        VARCHAR(20) DEFAULT 'admin',
    create_time DATETIME
);

-- ---------- 2. 分类表 ----------
CREATE TABLE IF NOT EXISTS t_category (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(50) NOT NULL,
    icon        VARCHAR(50),
    sort_order  INT DEFAULT 0,
    create_time DATETIME
);

-- ---------- 3. 博客表 ----------
CREATE TABLE IF NOT EXISTS t_blog (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    title       VARCHAR(200)  NOT NULL,
    slug        VARCHAR(100),
    summary     VARCHAR(500),
    content     TEXT,
    cover       VARCHAR(255),
    category_id INT,
    tags        VARCHAR(200),
    views       INT DEFAULT 0,
    like_count  INT DEFAULT 0,
    recommend   TINYINT DEFAULT 0,
    published   TINYINT DEFAULT 1,
    password    VARCHAR(64),
    publish_time DATETIME,
    deleted     TINYINT DEFAULT 0,
    create_time DATETIME,
    update_time DATETIME
);

-- ---------- 4. 博客评论表（支持楼中楼：parent_id 自关联） ----------
CREATE TABLE IF NOT EXISTS t_comment (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    blog_id     INT NOT NULL,
    parent_id   INT DEFAULT 0,
    nickname    VARCHAR(50),
    email       VARCHAR(100),
    avatar      VARCHAR(255),
    content     VARCHAR(1000),
    is_admin    TINYINT DEFAULT 0,
    is_read     TINYINT DEFAULT 0,
    visible     TINYINT DEFAULT 1,
    create_time DATETIME
);

-- ---------- 5. 留言板表（同样支持楼中楼） ----------
CREATE TABLE IF NOT EXISTS t_message (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    parent_id   INT DEFAULT 0,
    nickname    VARCHAR(50),
    avatar      VARCHAR(255),
    content     VARCHAR(1000),
    is_admin    TINYINT DEFAULT 0,
    is_read     TINYINT DEFAULT 0,
    create_time DATETIME
);

-- ---------- 6. 友情链接表 ----------
CREATE TABLE IF NOT EXISTS t_friend_link (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(50) NOT NULL,
    url         VARCHAR(255),
    logo        VARCHAR(255),
    description VARCHAR(200),
    sort_order  INT DEFAULT 0,
    status      TINYINT DEFAULT 1,
    create_time DATETIME
);

-- ---------- 7. 照片墙 ----------
CREATE TABLE IF NOT EXISTS t_photo (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    title       VARCHAR(100),
    url         VARCHAR(255) NOT NULL,
    description VARCHAR(300),
    place       VARCHAR(100),
    shoot_time  VARCHAR(30),
    sort_order  INT DEFAULT 0,
    create_time DATETIME
);

-- ---------- 8. 音乐盒 ----------
CREATE TABLE IF NOT EXISTS t_music (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    title       VARCHAR(100),
    artist      VARCHAR(100),
    cover       VARCHAR(255),
    url         VARCHAR(255),
    lyrics      TEXT,
    sort_order  INT DEFAULT 0
);

-- ---------- 索引 ----------
CREATE INDEX IF NOT EXISTS idx_blog_category ON t_blog (category_id);
CREATE INDEX IF NOT EXISTS idx_blog_time     ON t_blog (create_time);
CREATE INDEX IF NOT EXISTS idx_comment_blog  ON t_comment (blog_id);
CREATE INDEX IF NOT EXISTS idx_message_pid   ON t_message (parent_id);


-- ----------------------------
-- 站点运行时配置（后台可编辑）
-- ----------------------------
CREATE TABLE IF NOT EXISTS t_config (
    config_key   VARCHAR(100) PRIMARY KEY,
    config_value VARCHAR(500)
);
