package com.miguang.blog.config;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 安全响应头：对齐 Halo / mblog 等成熟博客的基础加固。
 * <ul>
 *   <li>X-Content-Type-Options: nosniff —— 禁止浏览器嗅探 MIME，配合上传魔数校验双保险</li>
 *   <li>X-Frame-Options: SAMEORIGIN —— 防点击劫持（后台页面被 iframe 套壳钓鱼）</li>
 *   <li>Referrer-Policy: strict-origin-when-cross-origin —— 出站链接不泄露完整 URL（含文章路径参数）</li>
 * </ul>
 */
@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        chain.doFilter(request, response);
    }
}
