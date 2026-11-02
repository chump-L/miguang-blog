package com.miguang.blog.config;

import com.miguang.blog.service.impl.VisitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 前台页面访问统计过滤器：
 * 只统计"内容页面"的 GET 请求——后台、API、静态资源、上传文件一律不算。
 * 统计异常在 VisitService 内部吞掉，绝不影响正常访问。
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class VisitorFilter extends OncePerRequestFilter {

    private static final String[] SKIP_PREFIXES = {
            "/admin", "/api", "/upload", "/css", "/js", "/img", "/lib",
            "/favicon", "/h2-console", "/error", "/robots.txt"
    };

    @Autowired
    private VisitService visitService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            String uri = request.getRequestURI();
            boolean skip = false;
            for (String p : SKIP_PREFIXES) {
                if (uri.startsWith(p)) {
                    skip = true;
                    break;
                }
            }
            if (!skip) {
                visitService.record(request);
            }
        }
        chain.doFilter(request, response);
    }
}
