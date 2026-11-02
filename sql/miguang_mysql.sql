-- ============================================================
--  觅光 · 个人博客系统  MySQL 建库脚本（5.7 / 8.0 通用）
--
--  用法：
--    mysql -uroot -p < miguang_mysql.sql
--  或在客户端里：
--    source /path/to/miguang_mysql.sql;
--
--  执行完后，把 application.yml 的 spring.profiles.active 设为 mysql 再启动：
--    java -jar miguang-blog.jar --spring.profiles.active=mysql
--
--  注意：
--    1. Spring 只能建表、不能建库，所以「建库」这一步必须手动跑本脚本。
--    2. 表结构本身由程序启动时的 db/schema-mysql.sql 自动维护（全部 IF NOT EXISTS）。
--       这里额外带上完整表结构 + 索引，方便只想用命令行准备环境的人一次到位。
-- ============================================================

CREATE DATABASE IF NOT EXISTS `miguang_blog`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE `miguang_blog`;

-- ------------------------------------------------------------
-- 1. 用户表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_user` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `username`    VARCHAR(50)  NOT NULL COMMENT '登录账号',
    `password`    VARCHAR(128) NOT NULL COMMENT '密码（BCrypt 加盐哈希）',
    `nickname`    VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    `avatar`      VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
    `email`       VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    `intro`       VARCHAR(500) DEFAULT NULL COMMENT '个人简介',
    `role`        VARCHAR(20)  DEFAULT 'admin' COMMENT '角色',
    `create_time` DATETIME     DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- ------------------------------------------------------------
-- 2. 分类表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_category` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(50) NOT NULL COMMENT '分类名称',
    `icon`        VARCHAR(50) DEFAULT NULL COMMENT '图标（emoji）',
    `sort_order`  INT         DEFAULT 0 COMMENT '排序，越小越靠前',
    `create_time` DATETIME    DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_sort` (`sort_order`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '博客分类表';

-- ------------------------------------------------------------
-- 3. 博客表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_blog` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `title`       VARCHAR(200) NOT NULL COMMENT '标题',
    `slug`       VARCHAR(100) DEFAULT NULL COMMENT '自定义链接（/post/{slug}），空则走 /blog/{id}',
    `summary`     VARCHAR(500) DEFAULT NULL COMMENT '摘要',
    `content`     LONGTEXT     COMMENT '正文（HTML）',
    `cover`       VARCHAR(255) DEFAULT NULL COMMENT '封面图地址',
    `category_id` INT          DEFAULT NULL COMMENT '所属分类',
    `tags`        VARCHAR(200) DEFAULT NULL COMMENT '标签，英文逗号分隔',
    `views`       INT          DEFAULT 0 COMMENT '阅读量',
    `like_count`  INT          DEFAULT 0 COMMENT '点赞数',
    `recommend`   TINYINT      DEFAULT 0 COMMENT '是否推荐：1是 0否',
    `published`   TINYINT      DEFAULT 1 COMMENT '状态：1已发布 0草稿',
    `create_time` DATETIME     DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME     DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_category` (`category_id`),
    KEY `idx_time` (`create_time`),
    KEY `idx_published` (`published`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '博客文章表';

-- ------------------------------------------------------------
-- 4. 评论表（parent_id 自关联实现楼中楼）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_comment` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `blog_id`     INT           NOT NULL COMMENT '所属博客',
    `parent_id`   INT           DEFAULT 0 COMMENT '父评论id，0为顶层',
    `nickname`    VARCHAR(50)   DEFAULT NULL COMMENT '昵称',
    `email`       VARCHAR(100)  DEFAULT NULL COMMENT '邮箱',
    `avatar`      VARCHAR(255)  DEFAULT NULL COMMENT '头像',
    `content`     VARCHAR(1000) DEFAULT NULL COMMENT '评论内容',
    `is_admin`    TINYINT       DEFAULT 0 COMMENT '是否博主：1是 0否',
    `create_time` DATETIME      DEFAULT NULL COMMENT '评论时间',
    PRIMARY KEY (`id`),
    KEY `idx_blog` (`blog_id`),
    KEY `idx_parent` (`parent_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '博客评论表';

-- ------------------------------------------------------------
-- 5. 留言板表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_message` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `parent_id`   INT           DEFAULT 0 COMMENT '父留言id，0为顶层',
    `nickname`    VARCHAR(50)   DEFAULT NULL COMMENT '昵称',
    `avatar`      VARCHAR(255)  DEFAULT NULL COMMENT '头像',
    `content`     VARCHAR(1000) DEFAULT NULL COMMENT '留言内容',
    `is_admin`    TINYINT       DEFAULT 0 COMMENT '是否博主：1是 0否',
    `create_time` DATETIME      DEFAULT NULL COMMENT '留言时间',
    PRIMARY KEY (`id`),
    KEY `idx_parent` (`parent_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '留言板表';

-- ------------------------------------------------------------
-- 6. 友情链接表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_friend_link` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(50)  NOT NULL COMMENT '站点名称',
    `url`         VARCHAR(255) DEFAULT NULL COMMENT '站点地址',
    `logo`        VARCHAR(255) DEFAULT NULL COMMENT '头像 / Logo',
    `description` VARCHAR(200) DEFAULT NULL COMMENT '站点描述',
    `sort_order`  INT          DEFAULT 0 COMMENT '排序',
    `create_time` DATETIME     DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '友情链接表';

-- ------------------------------------------------------------
-- 7. 照片墙
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_photo` (
    `id`          INT AUTO_INCREMENT COMMENT '主键',
    `title`       VARCHAR(100) DEFAULT NULL COMMENT '标题',
    `url`         VARCHAR(255) NOT NULL COMMENT '图片地址',
    `description` VARCHAR(300) DEFAULT NULL COMMENT '描述',
    `place`       VARCHAR(100) DEFAULT NULL COMMENT '拍摄地点',
    `shoot_time`  VARCHAR(30)  DEFAULT NULL COMMENT '拍摄时间',
    `sort_order`  INT          DEFAULT 0 COMMENT '排序',
    `create_time` DATETIME     DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '照片墙表';

-- ------------------------------------------------------------
-- 8. 音乐盒
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_music` (
    `id`         INT AUTO_INCREMENT COMMENT '主键',
    `title`      VARCHAR(100) DEFAULT NULL COMMENT '曲名',
    `artist`     VARCHAR(100) DEFAULT NULL COMMENT '歌手 / 作者',
    `cover`      VARCHAR(255) DEFAULT NULL COMMENT '封面',
    `url`        VARCHAR(255) DEFAULT NULL COMMENT '音频地址',
    `sort_order` INT          DEFAULT 0 COMMENT '排序',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '音乐盒表';

-- ------------------------------------------------------------
-- 预置管理员账号：admin / 123456
-- 种子账号存的是 123456 的旧 MD5 摘要，首次登录时程序会自动升级为 BCrypt 加盐哈希；登录后请在后台「个人资料」里改掉密码
-- ------------------------------------------------------------
INSERT INTO `t_user` (`username`, `password`, `nickname`, `avatar`, `email`, `intro`, `role`, `create_time`)
SELECT 'admin',
       'e10adc3949ba59abbe56e057f20f883e',
       '小李',
       '/img/avatar/avatar.jpg',
       'miguang@example.com',
       '白天写别人要的业务代码，晚上写自己想写的。',
       'admin',
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_user` WHERE `username` = 'admin');

-- ------------------------------------------------------------
-- 其余演示数据（分类 / 文章 / 评论 / 留言 / 友链 / 照片 / 音乐）
-- 由程序首次启动时读取 resources/seed/seed.json 自动写入，
-- 这里不再重复，避免两边数据不一致。
-- ------------------------------------------------------------

SELECT '觅光博客数据库初始化完成' AS result,
       (SELECT COUNT(*) FROM t_user) AS user_count;
