package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Mp3Util;
import com.miguang.blog.common.Result;
import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.service.ConfigService;
import com.miguang.blog.entity.Music;
import com.miguang.blog.service.MusicService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台音乐盒管理
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/music")
public class AdminMusicController {

    private static final Logger log = LoggerFactory.getLogger(AdminMusicController.class);

    @Autowired
    private MusicService musicService;

    @Autowired
    private SiteProperties siteProperties;

    @Autowired
    private ConfigService configService;

    @GetMapping("/list")
    public String list(Model model) {
        model.addAttribute("playlist", musicService.listAll());
        return "admin/music-list";
    }

    @PostMapping("/save")
    @ResponseBody
    public Result<Object> save(Music music) {
        if (music.getId() == null) {
            musicService.save(music);
            return Result.ok("曲目已添加", null);
        }
        musicService.update(music);
        return Result.ok("曲目已更新", null);
    }

    @GetMapping("/get")
    @ResponseBody
    public Result<Music> get(@RequestParam Integer id) {
        return Result.ok(musicService.getById(id));
    }

    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        musicService.delete(id);
        return Result.ok("曲目已删除", null);
    }

    /* ==================== 批量上传 ==================== */

    /**
     * 批量上传 mp3：文件落盘 upload/music/，自动从 ID3 标签读歌名/歌手/封面，
     * 没有标签时按「歌名 - 歌手.mp3」的文件名约定解析。同名同歌手的已存在则跳过。
     */
    @PostMapping("/upload")
    @ResponseBody
    public Result<List<Map<String, Object>>> upload(@RequestParam("files") MultipartFile[] files) {
        List<Map<String, Object>> results = new ArrayList<>();
        int okCount = 0;
        if (files == null || files.length == 0) {
            return Result.fail("没有收到任何文件");
        }
        // 先查一遍现有曲目，用于去重
        Map<String, Integer> existing = new HashMap<>();
        int maxSort = 0;
        for (Music m : musicService.listAll()) {
            existing.put(key(m.getTitle(), m.getArtist()), 1);
            if (m.getSortOrder() != null) {
                maxSort = Math.max(maxSort, m.getSortOrder());
            }
        }

        File musicDir = new File(configService.getUploadPath(), "music");
        File coverDir = new File(musicDir, "cover");
        if (!musicDir.exists()) musicDir.mkdirs();
        if (!coverDir.exists()) coverDir.mkdirs();

        for (MultipartFile f : files) {
            Map<String, Object> r = new HashMap<>();
            String origin = f.getOriginalFilename() == null ? "unknown.mp3" : f.getOriginalFilename();
            r.put("file", origin);
            if (f.isEmpty()) {
                r.put("status", "fail");
                r.put("message", "空文件");
                results.add(r);
                continue;
            }
            File temp = null;
            try {
                // ---------- 1. 先落临时文件，解析标签 ----------
                temp = new File(musicDir, ".tmp-" + System.currentTimeMillis() + "-" + okCount + ".mp3");
                saveTo(f, temp);

                Mp3Util.Tags tags = Mp3Util.parse(temp);
                String[] fn = Mp3Util.fromFileName(origin); // 按「原始文件名」兜底，不受落盘重命名影响
                String title = firstNonEmpty(cleanTag(tags.title), cleanTag(fn[0]));
                String artist = firstNonEmpty(cleanTag(tags.artist), cleanTag(fn[1]));
                title = truncate(title, 100);
                artist = truncate(artist, 100);

                // ---------- 2. 查重（未入库前，零残留） ----------
                if (existing.containsKey(key(title, artist))) {
                    r.put("status", "skip");
                    r.put("message", "已存在同名同歌手曲目，跳过");
                    results.add(r);
                    continue;
                }

                // ---------- 3. 定稿文件名（冲突加后缀） ----------
                String base = safeName(origin);
                File dest = new File(musicDir, base);
                if (dest.exists()) {
                    String stem = base.lastIndexOf('.') > 0 ? base.substring(0, base.lastIndexOf('.')) : base;
                    String ext = base.lastIndexOf('.') > 0 ? base.substring(base.lastIndexOf('.')) : ".mp3";
                    dest = new File(musicDir, stem + "_" + System.currentTimeMillis() + ext);
                }
                if (!temp.renameTo(dest)) {
                    saveTo(f, dest);
                    temp.delete();
                }
                temp = null;
                String url = "/upload/music/" + dest.getName();

                // ---------- 4. 内嵌封面落盘 ----------
                String coverUrl = "";
                if (tags.coverData != null && tags.coverData.length > 0) {
                    try {
                        String coverName = Integer.toHexString(
                                (title + "|" + artist).hashCode()) + "." + tags.coverExt;
                        File coverFile = new File(coverDir, coverName);
                        if (!coverFile.exists()) {
                            try (OutputStream os = new FileOutputStream(coverFile)) {
                                os.write(tags.coverData);
                            }
                        }
                        coverUrl = "/upload/music/cover/" + coverName;
                    } catch (Exception e) {
                        log.warn("写封面失败：{}", origin, e);
                    }
                }

                // ---------- 5. 入库 ----------
                Music m = new Music();
                m.setTitle(title);
                m.setArtist(artist);
                m.setUrl(url);
                m.setCover(coverUrl);
                m.setSortOrder(++maxSort);
                musicService.save(m);
                existing.put(key(title, artist), 1);

                r.put("status", "ok");
                r.put("title", title);
                r.put("artist", artist);
                r.put("message", tags.coverData != null ? "已导入（含内嵌封面）" : "已导入");
                okCount++;
            } catch (Exception e) {
                log.error("导入 {} 失败", origin, e);
                r.put("status", "fail");
                r.put("message", "导入失败：" + e.getMessage());
            } finally {
                if (temp != null && temp.exists()) {
                    temp.delete();
                }
            }
            results.add(r);
        }
        return Result.ok("导入完成：成功 " + okCount + " / 共 " + files.length, results);
    }

    private static String key(String title, String artist) {
        return (title == null ? "" : title.trim()) + "||" + (artist == null ? "" : artist.trim());
    }

    /**
     * 清洗标签值：全是问号（源文件标签已损坏）、酷我等下载缓存的占位值，一律视为空，
     * 让后续逻辑回退到按文件名解析。
     */
    private static String cleanTag(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        if (t.isEmpty() || t.matches("[?？\\s]+") || t.toLowerCase().contains("kuwo")) {
            return "";
        }
        return t;
    }

    private static String firstNonEmpty(String a, String b) {
        return (a != null && !a.trim().isEmpty()) ? a.trim() : (b == null ? "" : b.trim());
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** 去掉路径部分和非法字符，只留文件名 */
    private static String safeName(String origin) {
        String name = origin.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\/:*?\"<>|\r\n]", "_").trim();
        return name.isEmpty() ? "music_" + System.currentTimeMillis() + ".mp3" : name;
    }

    private static void saveTo(MultipartFile f, File dest) throws Exception {
        try (OutputStream os = new FileOutputStream(dest)) {
            os.write(f.getBytes());
        }
    }
}
