package com.miguang.blog.entity;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 博客评论（parentId = 0 为顶层评论，否则为楼中楼回复）
 */
public class Comment {

    private Integer id;
    private Integer blogId;
    private Integer parentId;
    private String nickname;
    private String email;
    private String avatar;
    private String content;
    private Integer isAdmin;
    private Integer isRead;
    /** 可见性：1 = 正常展示，0 = 待审核（评论先审后显开关打开时的新访客评论） */
    private Integer visible;
    private Date createTime;

    /** 关联字段：所属博客标题（后台评论管理页展示用） */
    private String blogTitle;

    /** 关联字段：被回复人昵称（楼中楼展示 "回复 @xxx"） */
    private String replyToNickname;

    /** 子评论集合（服务层组装） */
    private List<Comment> children = new ArrayList<>();

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getBlogId() {
        return blogId;
    }

    public void setBlogId(Integer blogId) {
        this.blogId = blogId;
    }

    public Integer getParentId() {
        return parentId;
    }

    public void setParentId(Integer parentId) {
        this.parentId = parentId;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Integer getIsAdmin() {
        return isAdmin;
    }

    public void setIsAdmin(Integer isAdmin) {
        this.isAdmin = isAdmin;
    }

    public Integer getIsRead() {
        return isRead;
    }

    public void setIsRead(Integer isRead) {
        this.isRead = isRead;
    }

    public Integer getVisible() {
        return visible;
    }

    public void setVisible(Integer visible) {
        this.visible = visible;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public String getBlogTitle() {
        return blogTitle;
    }

    public void setBlogTitle(String blogTitle) {
        this.blogTitle = blogTitle;
    }

    public String getReplyToNickname() {
        return replyToNickname;
    }

    public void setReplyToNickname(String replyToNickname) {
        this.replyToNickname = replyToNickname;
    }

    public List<Comment> getChildren() {
        return children;
    }

    public void setChildren(List<Comment> children) {
        this.children = children;
    }
}
