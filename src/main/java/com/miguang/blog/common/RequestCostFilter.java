package com.miguang.blog.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import java.io.IOException;

/**
 * 请求耗时监控（借鉴 mblog 的 RequestCostFilter）。
 * <p>
 * 正常请求打 debug 日志；超过 1 秒的慢请求升级为 warn，
 * 方便发现慢查询或卡住的页面。
 */
@Component
@Order(1)
public class RequestCostFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(RequestCostFilter.class);

    /** 慢请求阈值（毫秒） */
    private static final long SLOW_THRESHOLD_MS = 1000L;

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        long start = System.currentTimeMillis();
        try {
            chain.doFilter(request, response);
        } finally {
            long cost = System.currentTimeMillis() - start;
            if (request instanceof HttpServletRequest) {
                HttpServletRequest req = (HttpServletRequest) request;
                String uri = req.getRequestURI();
                if (cost >= SLOW_THRESHOLD_MS) {
                    log.warn("慢请求 {} {} -> {} ms", req.getMethod(), uri, cost);
                } else {
                    log.debug("{} {} -> {} ms", req.getMethod(), uri, cost);
                }
            }
        }
    }

    @Override
    public void destroy() {
    }
}
