package com.miguang.blog.service;

import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.mapper.ConfigMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

/**
 * 站点运行时配置：键值存 t_config 表，后台可改，改完即时生效。
 * 取不到时回退到 application.yml 的默认值。
 */
@Service
public class ConfigService {

    public static final String KEY_UPLOAD_PATH = "upload.path";

    /** 评论先审后显开关（"1" = 开启） */
    public static final String KEY_COMMENT_AUDIT = "comment_audit";

    /** 打赏二维码图片地址（微信 / 支付宝，文章页打赏卡片用） */
    public static final String KEY_REWARD_WECHAT = "reward.wechat";
    public static final String KEY_REWARD_ALIPAY = "reward.alipay";

    /** 评论/留言敏感词库：逗号或换行分隔，空 = 不启用 */
    public static final String KEY_SENSITIVE_WORDS = "sensitive.words";

    /** 站点公告：空 = 不显示 */
    public static final String KEY_SITE_NOTICE = "site.notice";

    /**
     * 第三方统计代码（百度统计 / Google Analytics / Umami 等的整段 script）：
     * 原样输出到所有前台页面 </body> 前；空 = 不注入。
     * 仅管理员可在后台修改，属于受信任内容。
     */
    public static final String KEY_ANALYTICS = "site.analytics";

    private static final Logger log = LoggerFactory.getLogger(ConfigService.class);

    @Autowired
    private ConfigMapper configMapper;

    @Autowired
    private SiteProperties siteProperties;

    /** 上传路径缓存：/upload/** 每个请求都要解析，不能每次打库 */
    private volatile String uploadPathCache;

    /**
     * 键值读缓存：GlobalModelAdvice 每个请求都要读 5 个配置键（打赏/公告/统计代码等），
     * 这些键几乎不变，60 秒内直接走内存，写操作立即失效对应键。
     * 空串也缓存（表示"库里没配"），避免没配置的键每请求都白查一次库。
     */
    private final java.util.concurrent.ConcurrentHashMap<String, CachedValue> kvCache =
            new java.util.concurrent.ConcurrentHashMap<String, CachedValue>();

    private static final long KV_TTL_MS = 60_000L;

    private static final class CachedValue {
        final String value;
        final long expireAt;
        CachedValue(String value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }

    public String get(String key, String defaultValue) {
        long now = System.currentTimeMillis();
        CachedValue cached = kvCache.get(key);
        if (cached != null && cached.expireAt > now) {
            return cached.value.isEmpty() ? defaultValue : cached.value;
        }
        String v = configMapper.selectByKey(key);
        String stored = (v == null) ? "" : v.trim();
        kvCache.put(key, new CachedValue(stored, now + KV_TTL_MS));
        return stored.isEmpty() ? defaultValue : stored;
    }

    public void set(String key, String value) {
        if (configMapper.updateValue(key, value) == 0) {
            configMapper.insert(key, value);
        }
        kvCache.remove(key);
        if (KEY_UPLOAD_PATH.equals(key)) {
            uploadPathCache = value.trim();
        }
    }

    /** 当前生效的上传根目录（相对路径按工作目录解析） */
    public String getUploadPath() {
        if (uploadPathCache == null) {
            synchronized (this) {
                if (uploadPathCache == null) {
                    String v = configMapper.selectByKey(KEY_UPLOAD_PATH);
                    uploadPathCache = (v == null || v.trim().isEmpty())
                            ? siteProperties.getUploadPath() : v.trim();
                }
            }
        }
        return uploadPathCache;
    }

    /**
     * 修改上传根目录，可选把旧目录里的历史文件复制过去（只复制不删除，安全第一）。
     *
     * @return 复制的文件数
     */
    public long changeUploadPath(String newPath, boolean migrateFiles) throws IOException {
        String oldPath = getUploadPath();
        File oldDir = new File(oldPath).getCanonicalFile();
        File newDir = new File(newPath).getCanonicalFile();
        if (!newDir.exists() && !newDir.mkdirs()) {
            throw new IOException("无法创建目录：" + newPath);
        }

        long copied = 0;
        if (migrateFiles && oldDir.isDirectory() && !oldDir.equals(newDir)) {
            try (Stream<Path> files = Files.walk(oldDir.toPath())) {
                copied = files
                        .filter(Files::isRegularFile)
                        .filter(p -> !p.getFileName().toString().startsWith(".tmp-"))
                        .mapToLong(p -> {
                            Path dest = newDir.toPath().resolve(oldDir.toPath().relativize(p));
                            try {
                                if (!Files.exists(dest)) {
                                    Files.createDirectories(dest.getParent());
                                    Files.copy(p, dest, StandardCopyOption.REPLACE_EXISTING);
                                    return 1L;
                                }
                                return 0L; // 已存在则跳过
                            } catch (IOException e) {
                                log.warn("迁移文件失败：{} -> {}", p, dest, e);
                                return 0L;
                            }
                        })
                        .sum();
            }
            log.info("上传目录迁移完成：{} -> {}，复制 {} 个文件", oldDir, newDir, copied);
        }

        set(KEY_UPLOAD_PATH, newPath);
        return copied;
    }

    /** 统计目录下的文件数和总字节数（配置页展示用） */
    public long[] statDir(File dir) {
        long count = 0;
        long bytes = 0;
        if (dir != null && dir.isDirectory()) {
            try (Stream<Path> files = Files.walk(dir.toPath())) {
                for (Path p : files.filter(Files::isRegularFile).toArray(Path[]::new)) {
                    count++;
                    bytes += Files.size(p);
                }
            } catch (IOException ignore) {
            }
        }
        return new long[]{count, bytes};
    }
}
