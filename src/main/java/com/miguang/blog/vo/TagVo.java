package com.miguang.blog.vo;

/**
 * 标签云条目
 */
public class TagVo {

    private String name;
    private int count;

    public TagVo() {
    }

    public TagVo(String name, int count) {
        this.name = name;
        this.count = count;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getCount() {
        return count;
    }

    public void setCount(int count) {
        this.count = count;
    }
}
