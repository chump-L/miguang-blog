package com.miguang.blog.common;

/**
 * 业务异常：由 GlobalExceptionHandler 统一捕获并友好返回
 */
public class BlogException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private Integer code = 500;

    public BlogException(String message) {
        super(message);
    }

    public BlogException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    public BlogException(String message, Throwable cause) {
        super(message, cause);
    }

    public Integer getCode() {
        return code;
    }

    public void setCode(Integer code) {
        this.code = code;
    }
}
