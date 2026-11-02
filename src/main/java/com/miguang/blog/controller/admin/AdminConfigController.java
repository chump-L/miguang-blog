package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Result;
import com.miguang.blog.service.ConfigService;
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

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * 后台系统设置：上传文件存放路径等运行时配置
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/config")
public class AdminConfigController {

    private static final Logger log = LoggerFactory.getLogger(AdminConfigController.class);

    @Autowired
    private ConfigService configService;

    @GetMapping
    public String page(Model model) {
        String uploadPath = configService.getUploadPath();
        File dir = new File(uploadPath);
        long[] stat = configService.statDir(dir);

        model.addAttribute("uploadPath", uploadPath);
        model.addAttribute("absPath", dir.getAbsolutePath());
        model.addAttribute("fileCount", stat[0]);
        model.addAttribute("fileBytes", stat[1]);
        // 评论先审后显开关
        model.addAttribute("commentAudit", "1".equals(configService.get(ConfigService.KEY_COMMENT_AUDIT, "0")));
        // 打赏二维码
        model.addAttribute("rewardWechat", configService.get(ConfigService.KEY_REWARD_WECHAT, ""));
        model.addAttribute("rewardAlipay", configService.get(ConfigService.KEY_REWARD_ALIPAY, ""));
        // 敏感词库 / 站点公告 / 统计代码
        model.addAttribute("sensitiveWords", configService.get(ConfigService.KEY_SENSITIVE_WORDS, ""));
        model.addAttribute("siteNotice", configService.get(ConfigService.KEY_SITE_NOTICE, ""));
        model.addAttribute("analyticsCode", configService.get(ConfigService.KEY_ANALYTICS, ""));
        return "admin/config";
    }

    /**
     * 第三方统计代码（百度统计 / GA / Umami 等）：整段 script 原样注入前台页面尾部。
     * 只有管理员能改，属于受信任内容，不做转义。
     */
    @PostMapping("/analytics")
    @ResponseBody
    public Result<Object> analytics(@RequestParam("code") String code) {
        configService.set(ConfigService.KEY_ANALYTICS, code == null ? "" : code.trim());
        return Result.ok(code == null || code.trim().isEmpty()
                ? "统计代码已清空（前台不再注入）" : "统计代码已保存，全站即时生效", null);
    }

    /**
     * 评论/留言敏感词库：逗号或换行分隔，留空 = 不启用。
     */
    @PostMapping("/sensitive")
    @ResponseBody
    public Result<Object> sensitive(@RequestParam("words") String words) {
        configService.set(ConfigService.KEY_SENSITIVE_WORDS, words == null ? "" : words.trim());
        long n = words == null || words.trim().isEmpty() ? 0
                : words.split("[,，\\n\\r]+").length;
        return Result.ok(n > 0 ? "词库已保存，共 " + n + " 个敏感词，即时生效" : "已清空敏感词库（不再过滤）", null);
    }

    /**
     * 站点公告：保存后所有页面顶部显示，留空 = 不显示。
     */
    @PostMapping("/notice")
    @ResponseBody
    public Result<Object> notice(@RequestParam("notice") String notice) {
        configService.set(ConfigService.KEY_SITE_NOTICE, notice == null ? "" : notice.trim());
        return Result.ok(notice == null || notice.trim().isEmpty()
                ? "公告已清空（前台不再显示）" : "公告已保存，全站顶部即时生效", null);
    }

    /**
     * 评论先审后显开关：开启后访客的新评论进入待审队列，后台"通过"后才在前台展示。
     */
    @PostMapping("/commentAudit")
    @ResponseBody
    public Result<Object> commentAudit(@RequestParam("enabled") boolean enabled) {
        configService.set(ConfigService.KEY_COMMENT_AUDIT, enabled ? "1" : "0");
        log.info("评论先审后显开关：{}", enabled ? "开启" : "关闭");
        return Result.ok(enabled ? "已开启：新评论需审核通过后才展示" : "已关闭：评论发表后直接展示", null);
    }

    /**
     * 打赏二维码配置：两张图片地址（可在下方直接上传），前台文章页生成"打赏"卡片。
     */
    @PostMapping("/reward")
    @ResponseBody
    public Result<Object> reward(@RequestParam(value = "rewardWechat", required = false) String rewardWechat,
                                 @RequestParam(value = "rewardAlipay", required = false) String rewardAlipay) {
        configService.set(ConfigService.KEY_REWARD_WECHAT, rewardWechat == null ? "" : rewardWechat.trim());
        configService.set(ConfigService.KEY_REWARD_ALIPAY, rewardAlipay == null ? "" : rewardAlipay.trim());
        return Result.ok("打赏设置已保存", null);
    }

    @PostMapping("/save")
    @ResponseBody
    public Result<Map<String, Object>> save(@RequestParam("uploadPath") String uploadPath,
                                            @RequestParam(value = "migrate", defaultValue = "false") boolean migrate) {
        if (uploadPath == null || uploadPath.trim().isEmpty()) {
            return Result.fail("路径不能为空");
        }
        uploadPath = uploadPath.trim();
        if (uploadPath.equals(configService.getUploadPath())) {
            return Result.fail("新路径与当前路径相同");
        }

        // 目标目录可写性检查：建目录 + 写测试文件
        File dir = new File(uploadPath);
        try {
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.fail("无法创建目录：" + uploadPath + "，请检查路径与权限");
            }
            File probe = new File(dir, ".write-test-" + System.currentTimeMillis());
            if (!probe.createNewFile()) {
                return Result.fail("目录不可写：" + dir.getAbsolutePath());
            }
            probe.delete();
        } catch (IOException e) {
            return Result.fail("目录不可写：" + dir.getAbsolutePath() + "（" + e.getMessage() + "）");
        }

        long copied = 0;
        try {
            copied = configService.changeUploadPath(uploadPath, migrate);
        } catch (IOException e) {
            log.error("上传目录迁移失败", e);
            return Result.fail("迁移历史文件时出错：" + e.getMessage() + "（路径未生效，可取消勾选重试）");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("copied", copied);
        data.put("path", new File(uploadPath).getAbsolutePath());
        String msg = copied > 0
                ? "保存成功，已迁移 " + copied + " 个历史文件（旧目录文件保留未删）"
                : "保存成功，新路径已即时生效";
        return Result.ok(msg, data);
    }
}
