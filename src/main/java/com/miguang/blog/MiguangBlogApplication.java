package com.miguang.blog;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 觅光 · 个人博客 启动类
 * <p>
 * 于无声处听惊雷，于暗夜里觅微光。
 */
@SpringBootApplication
@EnableCaching
@EnableAsync
@EnableScheduling
@MapperScan("com.miguang.blog.mapper")
public class MiguangBlogApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext ctx = SpringApplication.run(MiguangBlogApplication.class, args);
        // 后台入口按配置打印，改了 miguang.admin-path 提示语不会骗人
        String base = ctx.getEnvironment().getProperty("miguang.admin-path", "admin");
        while (base.startsWith("/")) {
            base = base.substring(1);
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        System.out.println("\n" +
                "  __  __ ___ ____ _   _    _    _   _  ____\n" +
                " |  \\/  |_ _/ ___| | | |  / \\  | \\ | |/ ___|\n" +
                " | |\\/| || | |  _| | | | / _ \\ |  \\| | |  _\n" +
                " | |  | || | |_| | |_| |/ ___ \\| |\\  | |_| |\n" +
                " |_|  |_|___\\____|\\___//_/   \\_\\_| \\_|\\____|\n" +
                "\n  觅光博客已启动  ->  http://localhost:8080\n" +
                "  后台入口        ->  http://localhost:8080/" + base + "/login\n");
    }
}
