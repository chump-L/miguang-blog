package com.miguang.blog.controller.admin;

import com.miguang.blog.service.ConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 一键备份导出（对齐 Halo 的数据备份）：
 * 打包全部业务表为 JSON 的 zip，浏览器直接下载。
 * <p>
 * 说明：
 * · JSON 而非 SQL dump —— 跨 H2 / MySQL 都能读，人也能直接看；
 * · 不含上传目录的图片 / 音乐等二进制文件（体积不可控），页面有提示让站长另存该目录；
 * · 密码字段存的是 BCrypt 哈希，备份里也是哈希，不落明文。
 */
@RestController
@RequestMapping("${miguang.admin-path:admin}/backup")
public class AdminBackupController {

    private static final Logger log = LoggerFactory.getLogger(AdminBackupController.class);

    /** 需要导出的业务表（顺序即导出顺序） */
    private static final String[] TABLES = {
            "t_user", "t_config", "t_category", "t_blog", "t_comment",
            "t_message", "t_friend_link", "t_photo", "t_music", "t_visit_daily"
    };

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ConfigService configService;
    @Autowired
    private org.springframework.transaction.PlatformTransactionManager txManager;

    @GetMapping("/download")
    public void download(HttpServletResponse response) throws IOException {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        String fileName = "miguang-blog-backup-" + stamp + ".zip";

        response.setContentType("application/zip");
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8.name()));

        String uploadPath = configService.getUploadPath();
        try (ZipOutputStream zip = new ZipOutputStream(response.getOutputStream())) {
            // 备份说明
            put(zip, "README.txt", "觅光博客数据备份\n"
                    + "导出时间：" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\n"
                    + "内容：" + String.join(", ", TABLES) + " 共 " + TABLES.length + " 张表（JSON 数组格式）\n"
                    + "注意：不包含上传目录（" + uploadPath + "）下的图片、音乐等文件，请另行备份该目录。\n"
                    + "恢复方式：参考各 JSON 文件结构与 schema.sql 手工导入，或联系开发者。\n");
            // 各表 JSON
            for (String table : TABLES) {
                try {
                    Object data = jdbcTemplate.queryForList("SELECT * FROM " + table);
                    put(zip, table + ".json", toJson(data));
                } catch (Exception e) {
                    // 单表失败不影响整体（例如 t_visit_daily 在老库可能还没建）
                    log.warn("备份 {} 失败，已跳过：{}", table, e.getMessage());
                    put(zip, table + ".json.error.txt", String.valueOf(e.getMessage()));
                }
            }
        }
        log.info("已导出数据备份 {}", fileName);
    }

    private void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /** ObjectMapper 单例：注册 JavaTimeModule 兼容 H2 返回的 LocalDateTime */
    private static final com.fasterxml.jackson.databind.ObjectMapper OM = new com.fasterxml.jackson.databind.ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private String toJson(Object data) throws IOException {
        return OM.writerWithDefaultPrettyPrinter()
                .writeValueAsString(data == null ? new LinkedHashMap<>() : data);
    }

    /**
     * 备份导入恢复：上传本控制器导出的 zip，事务内按依赖序清空重灌。
     * ⚠️ 会覆盖当前库中全部业务数据，前端有二次确认。
     */
    @org.springframework.web.bind.annotation.PostMapping("/import")
    @org.springframework.web.bind.annotation.ResponseBody
    public Map<String, Object> imports(@org.springframework.web.bind.annotation.RequestParam("file")
                                       org.springframework.web.multipart.MultipartFile file) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        if (file == null || file.isEmpty()) {
            result.put("code", 400);
            result.put("msg", "请选择备份 zip 文件");
            return result;
        }
        java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                file.getInputStream(), StandardCharsets.UTF_8);
        Map<String, String> tableJson = new LinkedHashMap<>();
        java.util.zip.ZipEntry entry;
        try {
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (!name.endsWith(".json")) {
                    continue;   // 跳过 README / 错误文件
                }
                String table = name.substring(0, name.length() - ".json".length());
                if (java.util.Arrays.asList(TABLES).contains(table)) {
                    // Java 8 没有 InputStream.readAllBytes，手动读
                    java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                    byte[] chunk = new byte[4096];
                    int n;
                    while ((n = zip.read(chunk)) > 0) {
                        buf.write(chunk, 0, n);
                    }
                    tableJson.put(table, new String(buf.toByteArray(), StandardCharsets.UTF_8));
                }
            }
        } finally {
            zip.close();
        }
        if (tableJson.isEmpty()) {
            result.put("code", 400);
            result.put("msg", "zip 里没有找到任何表数据（文件名需形如 t_blog.json）");
            return result;
        }
        try {
            // 编程式事务：同一类内自调用不走代理，不能用 @Transactional
            org.springframework.transaction.support.TransactionTemplate tx =
                    new org.springframework.transaction.support.TransactionTemplate(txManager);
            tx.executeWithoutResult(status -> doImport(tableJson, result));
            result.put("code", 200);
            result.put("msg", "恢复完成，共 " + (result.size() - 2) + " 张表");
        } catch (Exception e) {
            log.error("备份导入失败", e);
            result.clear();
            result.put("code", 500);
            result.put("msg", "恢复失败，已回滚：" + e.getMessage());
        }
        return result;
    }

    /** 事务由 TransactionTemplate 管理（见 imports），先按外键依赖倒序清空，再按导出顺序插入 */
    public void doImport(Map<String, String> tableJson, Map<String, Object> result) {
        com.fasterxml.jackson.databind.ObjectMapper reader = new com.fasterxml.jackson.databind.ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        // 倒序清空（子表在前）
        for (int i = TABLES.length - 1; i >= 0; i--) {
            if (tableJson.containsKey(TABLES[i])) {
                jdbcTemplate.update("DELETE FROM " + TABLES[i]);
            }
        }
        // 正序插入
        for (String table : TABLES) {
            String json = tableJson.get(table);
            if (json == null) {
                continue;
            }
            try {
                List<Map<String, Object>> rows = reader.readValue(json,
                        reader.getTypeFactory().constructCollectionType(List.class, Map.class));
                for (Map<String, Object> row : rows) {
                    if (row.isEmpty()) {
                        continue;
                    }
                    String cols = String.join(", ", row.keySet());
                    String holders = String.join(", ", java.util.Collections.nCopies(row.size(), "?"));
                    jdbcTemplate.update("INSERT INTO " + table + " (" + cols + ") VALUES (" + holders + ")",
                            row.values().toArray());
                }
                result.put(table, rows.size());
            } catch (Exception e) {
                throw new IllegalStateException(table + " 导入失败：" + e.getMessage(), e);
            }
        }
        log.info("备份导入完成：{}", result);
    }
}
