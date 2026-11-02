package com.miguang.blog.common;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 分页结果封装，配合 PageHelper 使用
 */
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页数据 */
    private List<T> list = new ArrayList<>();
    /** 总记录数 */
    private long total;
    /** 当前页码（从 1 开始） */
    private int pageNum;
    /** 每页条数 */
    private int pageSize;
    /** 总页数 */
    private int pages;

    public PageResult() {
    }

    public PageResult(List<T> list, long total, int pageNum, int pageSize) {
        this.list = list;
        this.total = total;
        this.pageNum = pageNum;
        this.pageSize = pageSize;
        this.pages = pageSize <= 0 ? 0 : (int) Math.ceil((double) total / pageSize);
    }

    /** 是否还有下一页（用于"加载更多"） */
    public boolean isHasNext() {
        return pageNum < pages;
    }

    /** 是否还有上一页 */
    public boolean isHasPrev() {
        return pageNum > 1;
    }

    public List<T> getList() {
        return list;
    }

    public void setList(List<T> list) {
        this.list = list;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getPageNum() {
        return pageNum;
    }

    public void setPageNum(int pageNum) {
        this.pageNum = pageNum;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public int getPages() {
        return pages;
    }

    public void setPages(int pages) {
        this.pages = pages;
    }
}
