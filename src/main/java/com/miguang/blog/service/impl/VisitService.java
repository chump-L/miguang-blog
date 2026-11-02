package com.miguang.blog.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PreDestroy;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每日访问统计（对齐 Halo 的"日志与监控 / 统计"能力，轻量实现）：
 * 前台页面请求由 VisitorFilter 调 {@link #record}，按天累加 PV；
 * UV 按"会话 + 天"去重（同一个会话一天只算一个访客）。
 * <p>
 * 写入策略：先在内存里聚合（每个 GET 一次 upsert 在访问高峰下写库太频繁），
 * 由定时任务每 60 秒批量刷进 t_visit_daily，应用关闭时 @PreDestroy 兜底再刷一次。
 * 代价是崩溃/强杀时最多丢 60 秒的统计，对统计场景完全可接受。
 */
@Service
public class VisitService {

    private static final Logger log = LoggerFactory.getLogger(VisitService.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 内存缓冲：key = yyyy-MM-dd，value = [pv, uv]，synchronized 保护累加 */
    private final ConcurrentHashMap<String, long[]> buffer = new ConcurrentHashMap<String, long[]>();

    /** 记一次前台页面访问：只写内存，PV 恒 +1，UV 每会话每天最多 +1 */
    public void record(HttpServletRequest request) {
        String day = LocalDate.now().toString();
        HttpSession session = request.getSession();
        String flag = "uv-" + day;
        boolean newVisitor = !"1".equals(session.getAttribute(flag));
        if (newVisitor) {
            session.setAttribute(flag, "1");
        }
        long[] arr = buffer.get(day);
        if (arr == null) {
            long[] fresh = new long[2];
            arr = buffer.putIfAbsent(day, fresh);
            if (arr == null) {
                arr = fresh;
            }
        }
        synchronized (arr) {
            arr[0]++;
            if (newVisitor) {
                arr[1]++;
            }
        }
    }

    /** 每 60 秒把内存聚合批量刷进库；应用关停时再兜底刷一次 */
    @Scheduled(fixedDelay = 60_000L, initialDelay = 60_000L)
    @PreDestroy
    public void flush() {
        if (buffer.isEmpty()) {
            return;
        }
        List<Map.Entry<String, long[]>> batch = new ArrayList<Map.Entry<String, long[]>>(buffer.size());
        for (Map.Entry<String, long[]> e : buffer.entrySet()) {
            long[] arr = e.getValue();
            long pv, uv;
            synchronized (arr) {
                pv = arr[0];
                uv = arr[1];
                arr[0] = 0;
                arr[1] = 0;
            }
            if (pv > 0 || uv > 0) {
                batch.add(new HashMap.SimpleEntry<String, long[]>(e.getKey(), new long[]{pv, uv}));
            }
        }
        // 清零后如果这条 entry 只剩 0 就顺手移除，避免 map 里堆历史日期
        for (Map.Entry<String, long[]> e : batch) {
            try {
                jdbcTemplate.update(
                        "INSERT INTO t_visit_daily (visit_day, pv, uv) VALUES (?, ?, ?) "
                                + "ON DUPLICATE KEY UPDATE pv = pv + ?, uv = uv + ?",
                        e.getKey(), e.getValue()[0], e.getValue()[1],
                        e.getValue()[0], e.getValue()[1]);
            } catch (Exception ex) {
                // 统计失败绝不影响正常访问；把这批加回内存等下轮再试
                long[] arr = buffer.get(e.getKey());
                if (arr == null) {
                    arr = buffer.putIfAbsent(e.getKey(), new long[2]);
                    if (arr == null) {
                        arr = buffer.get(e.getKey());
                    }
                }
                synchronized (arr) {
                    arr[0] += e.getValue()[0];
                    arr[1] += e.getValue()[1];
                }
                log.warn("访问统计刷库失败，已回滚到内存待下轮重试: {}", ex.getMessage());
            }
        }
        for (Map.Entry<String, long[]> e : buffer.entrySet()) {
            long[] arr = e.getValue();
            synchronized (arr) {
                if (arr[0] == 0 && arr[1] == 0 && !e.getKey().equals(LocalDate.now().toString())) {
                    buffer.remove(e.getKey());
                }
            }
        }
    }

    /**
     * 最近 n 天的 PV / UV（含今天），没有数据的天自动补零。
     * 返回按时间升序的 [{day, pv, uv}, ...]
     */
    public List<Map<String, Object>> lastDays(int n) {
        // 先把区间内每天补零构造出来
        List<String> days = new ArrayList<String>();
        LocalDate today = LocalDate.now();
        for (int i = n - 1; i >= 0; i--) {
            days.add(today.minusDays(i).toString());
        }
        Map<String, Map<String, Object>> byDay = new HashMap<String, Map<String, Object>>();
        try {
            jdbcTemplate.query(
                    "SELECT visit_day, pv, uv FROM t_visit_daily WHERE visit_day >= ?",
                    rs -> {
                        Map<String, Object> row = new HashMap<>();
                        row.put("day", rs.getString("visit_day"));
                        row.put("pv", rs.getLong("pv"));
                        row.put("uv", rs.getLong("uv"));
                        byDay.put((String) row.get("day"), row);
                    }, days.get(0));
        } catch (Exception e) {
            log.debug("访问趋势查询失败: {}", e.getMessage());
        }
        // 内存里还没刷库的今天数据补上，仪表盘即时可见
        long[] todayArr = buffer.get(days.get(days.size() - 1));
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (String d : days) {
            Map<String, Object> row = byDay.get(d);
            if (row == null) {
                row = new HashMap<String, Object>();
                row.put("day", d);
                row.put("pv", 0L);
                row.put("uv", 0L);
            }
            if (todayArr != null && d.equals(days.get(days.size() - 1))) {
                synchronized (todayArr) {
                    row.put("pv", (Long) row.get("pv") + todayArr[0]);
                    row.put("uv", (Long) row.get("uv") + todayArr[1]);
                }
            }
            result.add(row);
        }
        return result;
    }
}
