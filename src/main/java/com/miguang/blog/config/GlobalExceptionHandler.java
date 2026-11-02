package com.miguang.blog.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miguang.blog.common.BlogException;
import com.miguang.blog.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 全局异常处理器。
 * <p>
 * 页面请求：返回友好错误页，并带正确的 HTTP 状态码（404 / 500）——
 * 状态码不对会让搜索引擎把"文章不存在"当正常页面收录，之前版本就踩了这个坑。
 * <p>
 * AJAX 请求：返回 JSON（body 里的 code 字段保持前端既有契约），HTTP 状态码同样修正。
 * 前端 admin.js / main.js 只读 body 里的 res.code，不依赖 HTTP 状态码，两种都兼容。
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GlobalModelAdvice globalModelAdvice;

    /** 业务异常：404（文章不存在）等 */
    @ExceptionHandler(BlogException.class)
    public ModelAndView handleBlog(BlogException e, HttpServletRequest request, HttpServletResponse response) {
        int status = e.getCode() >= 400 ? e.getCode() : 500;
        log.warn("业务异常 [{}] {} -> HTTP {}", request.getRequestURI(), e.getMessage(), status);

        if (isAjax(request)) {
            return writeJson(response, status, Result.fail(e.getCode(), e.getMessage()));
        }
        response.setStatus(status);
        return errorView(status, e.getMessage(), request);
    }

    /** 未预期异常：程序 bug、数据库故障等 */
    @ExceptionHandler(Exception.class)
    public ModelAndView handleOther(Exception e, HttpServletRequest request, HttpServletResponse response) {
        log.error("系统异常 [{}]", request.getRequestURI(), e);

        if (isAjax(request)) {
            return writeJson(response, 500, Result.fail("服务器开小差了：" + e.getMessage()));
        }
        response.setStatus(500);
        return errorView(500, e.getMessage() == null ? "未知异常" : e.getMessage(), request);
    }

    private ModelAndView errorView(int code, String message, HttpServletRequest request) {
        ModelAndView mv = new ModelAndView("error");
        // 错误页复用公共布局片段，必须补齐 @ModelAttribute 不会注入的全局变量
        globalModelAdvice.applyCommon(request, mv.getModelMap());
        mv.addObject("code", code);
        mv.addObject("message", message);
        mv.addObject("path", request.getRequestURI());
        return mv;
    }

    /**
     * 手写 JSON 到响应体（不用 @ResponseBody，这样同一个方法里才能按请求类型分叉）。
     * 写完返回 null 且已设置状态码，Spring 视为"响应已处理"。
     */
    private ModelAndView writeJson(HttpServletResponse response, int status, Result<?> result) {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        try {
            response.getWriter().write(objectMapper.writeValueAsString(result));
        } catch (IOException ignored) {
            // 连接已断开，无计可施
        }
        return null;
    }

    private boolean isAjax(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/api/")
                || "XMLHttpRequest".equals(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null
                && request.getHeader("Accept").contains("application/json"));
    }
}
