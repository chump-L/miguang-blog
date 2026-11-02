package com.miguang.blog.config;

import com.miguang.blog.common.Constants;
import com.miguang.blog.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 后台登录拦截器。
 * <p>
 * 对非管理员登录的所有后台路径统一拦截，防止有人在地址栏直接敲后台 URL 绕过登录。
 * 两处细化：
 * 1. AJAX 请求返回 401 JSON，而不是重定向（否则前端会拿到一整页 HTML）；
 * 2. 登录页与静态资源放行，避免死循环。
 * <p>
 * 后台路径前缀由 miguang.admin-path 配置驱动，拦截规则在 {@link WebMvcConfig}
 * 注册时按配置动态生成，登录页路径通过构造器传入。
 */
public class LoginInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(LoginInterceptor.class);

    /** 后台登录页完整路径（按配置生成） */
    private final String loginPath;

    public LoginInterceptor(String loginPath) {
        this.loginPath = loginPath;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {

        String uri = request.getRequestURI();
        User user = (User) request.getSession().getAttribute(Constants.SESSION_USER);

        if (user != null) {
            return true;
        }

        log.warn("未登录访问后台被拦截: {}", uri);

        if (isAjax(request)) {
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"msg\":\"登录已失效，请重新登录\",\"data\":null}");
        } else {
            response.sendRedirect(request.getContextPath() + loginPath);
        }
        return false;
    }

    /**
     * 判断是否 AJAX / fetch 请求
     */
    private boolean isAjax(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        String accept = request.getHeader("Accept");
        return "XMLHttpRequest".equals(requestedWith)
                || (accept != null && accept.contains("application/json"));
    }
}
