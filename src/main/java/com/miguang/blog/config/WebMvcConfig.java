package com.miguang.blog.config;

import com.miguang.blog.service.ConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import org.springframework.web.util.UriUtils;

import java.io.File;
import java.io.IOException;

/**
 * Web 层配置：注册拦截器、把上传目录暴露为 /upload/** 静态资源。
 * 上传目录由 ConfigService 实时提供，后台改路径无需重启即生效。
 * <p>
 * 后台路径前缀（miguang.admin-path）在这里决定拦截范围；
 * 控制器映射用同样的占位符解析，两边永远一致。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Autowired
    private SiteProperties siteProperties;

    @Autowired
    private ConfigService configService;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        String base = siteProperties.getAdminBase();

        // 第一道：登录校验
        registry.addInterceptor(new LoginInterceptor(base + "/login"))
                .addPathPatterns(base + "/**")
                .excludePathPatterns(
                        base + "/login",
                        base + "/doLogin"
                );

        // 第二道：CSRF 校验（登录之后的写请求才会走到这里）
        registry.addInterceptor(new CsrfInterceptor())
                .addPathPatterns(base + "/**")
                .excludePathPatterns(
                        base + "/login",
                        base + "/doLogin"
                );
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/upload/**")
                // location 只是占位；真正按后台配置的当前路径实时解析
                .addResourceLocations("file:./__dynamic_upload__/")
                .setCachePeriod(86400)          // 图片缓存 1 天，二次访问不回源
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        // 链路传进来的是未解码的 URL 路径，中文/空格要先还原
                        String path = resourcePath.contains("%")
                                ? UriUtils.decode(resourcePath, "UTF-8") : resourcePath;
                        // 防目录穿越：解码后再规范化，必须仍在上传目录内
                        File root = new File(configService.getUploadPath()).getCanonicalFile();
                        File target = new File(root, path).getCanonicalFile();
                        if (!target.getPath().startsWith(root.getPath()) || !target.isFile()) {
                            return null;
                        }
                        return new FileSystemResource(target);
                    }
                });
    }
}
