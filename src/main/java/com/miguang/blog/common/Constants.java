package com.miguang.blog.common;

/**
 * 全局常量
 */
public final class Constants {

    private Constants() {
    }

    /** Session 中存放登录用户的 key */
    public static final String SESSION_USER = "loginUser";

    /** 本会话已阅读过的博客 id 集合（阅读量去重用） */
    public static final String SESSION_VIEWED_BLOGS = "viewedBlogs";

    /** 本会话已通过密码验证的博客 id 集合（文章密码访问用，对齐 Halo） */
    public static final String SESSION_UNLOCKED_BLOGS = "unlockedBlogs";

    /** 评论 / 留言算术验证码的正确答案（session 内一次性，用后即删） */
    public static final String SESSION_CAPTCHA = "captchaAnswer";

    /** 文章密码防爆破：本会话各文章的连错次数（Integer→Integer） */
    public static final String SESSION_PW_FAILS = "pwFails";

    /** 文章密码防爆破：本会话各文章的锁定截止时间（Integer→Long 毫秒时间戳） */
    public static final String SESSION_PW_LOCKS = "pwLocks";

    /** 管理员标识 */
    public static final int ADMIN_YES = 1;
    public static final int ADMIN_NO = 0;

    /** 博客状态 */
    public static final int PUBLISHED = 1;
    public static final int DRAFT = 0;

    /** 推荐位 */
    public static final int RECOMMEND_YES = 1;

    /** 顶层评论/留言的 parentId */
    public static final int TOP_LEVEL = 0;

    /** 评论可见性：1 = 已通过审核展示，0 = 待审核（先审后显） */
    public static final int COMMENT_VISIBLE = 1;
    public static final int COMMENT_PENDING = 0;

    /* 后台路径不再用常量写死 —— 改由 miguang.admin-path 配置驱动，
     * 见 SiteProperties#getAdminBase()。 */

    /* ==================== 用户输入长度上限 ====================
     * 必须和数据库字段宽度保持一致，否则超长内容会在 insert 阶段
     * 抛 SQL 异常，前端只看到一个 500，体验很差。
     * 对应 t_comment / t_message 的 nickname / email / content 字段。
     */
    public static final int MAX_NICKNAME_LEN = 50;
    public static final int MAX_EMAIL_LEN = 100;
    public static final int MAX_CONTENT_LEN = 1000;
}
