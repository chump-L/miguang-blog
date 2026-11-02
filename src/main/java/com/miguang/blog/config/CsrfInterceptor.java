package com.miguang.blog.config;

import com.miguang.blog.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.UUID;

/**
 * 管理端 CSRF 防护拦截器。
 * <p>
 * 做法（轻量实现，不引入 spring-security-csrf 整套机制）：
 * <ul>
 *   <li>每个会话持有一个随机 token，由 {@link GlobalModelAdvice} 注入到后台页面
 *       （meta 标签 + JS 全局变量）；</li>
 *   <li>本拦截器对后台的写请求（POST/PUT/DELETE）校验请求头 {@code X-CSRF-Token}
 *       或表单字段 {@code _csrf}，不一致直接 403；</li>
 *   <li>登录页与 doLogin 放行（登录前还没有可保护的会话状态）。</li>
 * </ul>
 * 配合 Session Cookie + 同源部署，第三方站点无法伪造跨站写请求。
 */
public class CsrfInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(CsrfInterceptor.class);

    /** Session 中存放 CSRF token 的 key，同时是页面 meta 名 */
    public static final String SESSION_KEY = "csrfToken";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String method = request.getMethod();
        if (!"POST".equalsIgnoreCase(method) && !"PUT".equalsIgnoreCase(method)
                && !"DELETE".equalsIgnoreCase(method) && !"PATCH".equalsIgnoreCase(method)) {
            return true;
        }

        String expected = currentToken(request);
        String supplied = request.getHeader("X-CSRF-Token");
        if (supplied == null || supplied.isEmpty()) {
            supplied = request.getParameter("_csrf");
        }

        if (expected != null && expected.equals(supplied)) {
            return true;
        }

        log.warn("CSRF 校验失败，已拒绝: {} {}", method, request.getRequestURI());
        if (isAjax(request)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":403,\"msg\":\"页面已过期，请刷新后重试\",\"data\":null}");
        } else {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("text/html;charset=UTF-8");
            response.getWriter().write("<html><body style=\"font-family:sans-serif;padding:40px;\">"
                    + "<h2>403 · CSRF 校验失败</h2>"
                    + "<p>页面停留太久已过期，请刷新页面后重试。</p>"
                    + "</body></html>");
        }
        return false;
    }

    /** 取（或懒创建）当前会话的 CSRF token */
    static String currentToken(HttpServletRequest request) {
        return currentToken(request.getSession());
    }

    static String currentToken(javax.servlet.http.HttpSession session) {
        Object token = session.getAttribute(SESSION_KEY);
        if (token instanceof String) {
            return (String) token;
        }
        String fresh = UUID.randomUUID().toString().replace("-", "");
        session.setAttribute(SESSION_KEY, fresh);
        return fresh;
    }

    private boolean isAjax(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        String accept = request.getHeader("Accept");
        return "XMLHttpRequest".equals(requestedWith)
                || (accept != null && accept.contains("application/json"));
    }
}
