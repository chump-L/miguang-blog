package com.miguang.blog.common;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/**
 * 视图层用的时间格式化工具。
 * Thymeleaf 里以静态方法调用：${T(com.miguang.blog.common.TimeUtils).ago(blog.createTime)}
 */
public final class TimeUtils {

    private TimeUtils() {
    }

    /**
     * 相对时间：刚刚 / 5 分钟前 / 3 小时前 / 2 天前 / 超过 30 天显示具体日期
     */
    public static String ago(Date date) {
        if (date == null) {
            return "";
        }
        long diff = System.currentTimeMillis() - date.getTime();
        if (diff < 0) {
            diff = 0;
        }
        long min = diff / 60000L;
        if (min < 1) {
            return "刚刚";
        }
        if (min < 60) {
            return min + " 分钟前";
        }
        long hour = min / 60;
        if (hour < 24) {
            return hour + " 小时前";
        }
        long day = hour / 24;
        if (day < 30) {
            return day + " 天前";
        }
        long month = day / 30;
        if (month < 12) {
            return month + " 个月前";
        }
        return (month / 12) + " 年前";
    }

    /**
     * 标准日期
     */
    public static String fmt(Date date, String pattern) {
        if (date == null) {
            return "";
        }
        return new SimpleDateFormat(pattern).format(date);
    }

    public static String ymd(Date date) {
        return fmt(date, "yyyy-MM-dd");
    }

    public static String ymdHm(Date date) {
        return fmt(date, "yyyy-MM-dd HH:mm");
    }

    /**
     * 只取"日"，时间轴里用
     */
    public static String day(Date date) {
        return fmt(date, "dd");
    }

    /**
     * 中文星期
     */
    public static String week(Date date) {
        if (date == null) {
            return "";
        }
        String[] w = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        return w[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    /**
     * 根据时间问候：早上好 / 下午好 / 晚上好
     */
    public static String greet() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 6) {
            return "夜深了";
        }
        if (h < 11) {
            return "早上好";
        }
        if (h < 14) {
            return "中午好";
        }
        if (h < 18) {
            return "下午好";
        }
        return "晚上好";
    }

    /**
     * 正文字数（去标签后的字符数，文章 meta 行展示用）
     */
    public static int wordCount(String content) {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        return content.replaceAll("<[^>]+>", "").replaceAll("\\s", "").length();
    }

    /**
     * 阅读时长估算：按中文 400 字/分钟
     */
    public static String readTime(String content) {
        if (content == null || content.isEmpty()) {
            return "1 分钟";
        }
        int len = content.replaceAll("<[^>]+>", "").length();
        int min = Math.max(1, (int) Math.ceil(len / 400.0));
        return min + " 分钟";
    }
}
