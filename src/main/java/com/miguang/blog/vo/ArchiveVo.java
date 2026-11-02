package com.miguang.blog.vo;

import com.miguang.blog.entity.Blog;

import java.util.ArrayList;
import java.util.List;

/**
 * 时间轴归档：一个月份 + 该月所有博客
 */
public class ArchiveVo {

    /** 格式：2026-09 */
    private String month;
    /** 该月博客数 */
    private int count;
    private List<Blog> blogs = new ArrayList<>();

    public ArchiveVo() {
    }

    public ArchiveVo(String month) {
        this.month = month;
    }

    public String getMonth() {
        return month;
    }

    public void setMonth(String month) {
        this.month = month;
    }

    public int getCount() {
        return count;
    }

    public void setCount(int count) {
        this.count = count;
    }

    public List<Blog> getBlogs() {
        return blogs;
    }

    public void setBlogs(List<Blog> blogs) {
        this.blogs = blogs;
    }

    public void addBlog(Blog blog) {
        this.blogs.add(blog);
        this.count = this.blogs.size();
    }
}
