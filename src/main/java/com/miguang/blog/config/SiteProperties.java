package com.miguang.blog.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 站点个性化配置，对应 application.yml 里的 miguang.*
 */
@Component
@ConfigurationProperties(prefix = "miguang")
public class SiteProperties {

    private String blogName = "觅光";
    private String blogSlogan = "于无声处听惊雷，于暗夜里觅微光";
    private String author = "小李";
    private String authorEmail = "miguang@example.com";
    private String icp = "";
    private String launchDate = "2026-09-17";
    private String uploadPath = "./upload/";
    private int pageSize = 6;
    /** 后台路径前缀（不含首尾斜杠），默认 admin */
    private String adminPath = "admin";
    /** 站点对外 URL（如 https://blog.example.com，结尾不带斜杠）。
     *  配置后详情页才会输出 og:url / og:image / canonical（社交分享卡片 + SEO 补全） */
    private String siteUrl = "";

    /**
     * 后台路径前缀（规范化：去掉首尾斜杠）。
     * 模板 / 重定向拼 URL 时用 {@link #getAdminBase()}。
     */
    public String getAdminBase() {
        String p = adminPath == null ? "admin" : adminPath.trim();
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        while (p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return "/" + (p.isEmpty() ? "admin" : p);
    }

    public String getBlogName() {
        return blogName;
    }

    public void setBlogName(String blogName) {
        this.blogName = blogName;
    }

    public String getBlogSlogan() {
        return blogSlogan;
    }

    public void setBlogSlogan(String blogSlogan) {
        this.blogSlogan = blogSlogan;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getAuthorEmail() {
        return authorEmail;
    }

    public void setAuthorEmail(String authorEmail) {
        this.authorEmail = authorEmail;
    }

    public String getIcp() {
        return icp;
    }

    public void setIcp(String icp) {
        this.icp = icp;
    }

    public String getLaunchDate() {
        return launchDate;
    }

    public void setLaunchDate(String launchDate) {
        this.launchDate = launchDate;
    }

    public String getUploadPath() {
        return uploadPath;
    }

    public void setUploadPath(String uploadPath) {
        this.uploadPath = uploadPath;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public String getAdminPath() {
        return adminPath;
    }

    public void setAdminPath(String adminPath) {
        this.adminPath = adminPath;
    }

    public String getSiteUrl() {
        return siteUrl;
    }

    public void setSiteUrl(String siteUrl) {
        this.siteUrl = siteUrl;
    }
}
