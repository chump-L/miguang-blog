package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Result;
import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.service.ConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 图片上传：博客封面、头像、照片墙、友链 logo 都走这里
 */
@RestController
@RequestMapping("${miguang.admin-path:admin}/upload")
public class UploadController {

    private static final Logger log = LoggerFactory.getLogger(UploadController.class);

    /** 允许的图片后缀 */
    private static final String[] ALLOW_EXT = {".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp"};

    @Autowired
    private SiteProperties siteProperties;

    @Autowired
    private ConfigService configService;

    @PostMapping
    public Result<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Result.fail("请选择要上传的文件");
        }

        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = original.contains(".")
                ? original.substring(original.lastIndexOf(".")).toLowerCase()
                : "";

        boolean allowed = false;
        for (String e : ALLOW_EXT) {
            if (e.equals(ext)) {
                allowed = true;
                break;
            }
        }
        if (!allowed) {
            return Result.fail("只允许上传 jpg / png / gif / webp / bmp 格式的图片");
        }

        // 魔数校验：后缀可伪装，文件头骗不了人。防止把 .html/.js 改名 .jpg 传上来
        if (!magicNumberMatches(file, ext)) {
            log.warn("上传文件魔数与后缀不符，已拒绝：{}", original);
            return Result.fail("文件内容与图片格式不符，已拒绝上传");
        }

        // 按天分目录，避免单目录文件过多；先规范化为绝对路径 ——
        // MultipartFile.transferTo() 对相对路径会解析到 Tomcat 临时目录而非工作目录，
        // 必须显式转绝对路径，否则落盘位置错乱甚至 FileNotFoundException
        String day = new SimpleDateFormat("yyyyMMdd").format(new Date());
        File root = new File(configService.getUploadPath()).getAbsoluteFile();
        File dir = new File(root, day);
        if (!dir.exists() && !dir.mkdirs()) {
            return Result.fail("创建上传目录失败");
        }

        String fileName = UUID.randomUUID().toString().replace("-", "") + ext;
        File dest = new File(dir, fileName).getAbsoluteFile();
        try {
            file.transferTo(dest);
            // 大图压缩：超宽高清原图一张几 MB，文章列表加载很吃亏。
            // jpg/png 等比缩到最长边 ≤1920px；gif（会丢动画）/webp（JDK 不支持读写）跳过
            if (".jpg".equals(ext) || ".jpeg".equals(ext) || ".png".equals(ext)) {
                shrinkIfNeeded(dest, ext, 1920);
            }
        } catch (IOException e) {
            log.error("图片上传失败", e);
            return Result.fail("图片上传失败：" + e.getMessage());
        }

        String url = "/upload/" + day + "/" + fileName;
        log.info("图片上传成功：{} -> {}", original, url);

        Map<String, String> data = new HashMap<>();
        data.put("url", url);
        data.put("name", original);
        return Result.ok("上传成功", data);
    }

    /**
     * 大图等比压缩：最长边超过 maxSide 时缩小重写，失败不影响上传结果（保留原图）。
     * jpeg 用 RGB 白底（JPEG 不支持透明，直接 drawImage 会把透明区画成黑色）。
     */
    private void shrinkIfNeeded(File dest, String ext, int maxSide) {
        try {
            java.awt.image.BufferedImage src = ImageIO.read(dest);
            if (src == null) {
                return;   // 不是可解析的位图（理论上魔数校验已挡掉），不动
            }
            int w = src.getWidth(), h = src.getHeight();
            if (w <= maxSide && h <= maxSide) {
                return;
            }
            double scale = Math.min((double) maxSide / w, (double) maxSide / h);
            int nw = Math.max(1, (int) Math.round(w * scale));
            int nh = Math.max(1, (int) Math.round(h * scale));

            boolean isJpeg = ".jpg".equals(ext) || ".jpeg".equals(ext);
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(
                    nw, nh, isJpeg ? java.awt.image.BufferedImage.TYPE_INT_RGB
                                   : java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = out.createGraphics();
            if (isJpeg) {
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, nw, nh);
            }
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, nw, nh, null);
            g.dispose();

            String format = isJpeg ? "jpg" : "png";
            ImageIO.write(out, format, dest);
            log.info("大图已压缩：{} {}x{} -> {}x{}", dest.getName(), w, h, nw, nh);
        } catch (Exception e) {
            log.warn("图片压缩失败，保留原图：{}", e.getMessage());
        }
    }

    /**
     * 校验文件头魔数与声称的后缀一致。
     * 参考 Halo 对附件的完整性校验思路：只认文件内容，不认文件名。
     */
    private boolean magicNumberMatches(MultipartFile file, String ext) {
        try (java.io.InputStream in = file.getInputStream()) {
            byte[] head = new byte[12];
            int n = in.read(head);
            if (n < 4) {
                return false;
            }
            if (".jpg".equals(ext) || ".jpeg".equals(ext)) {
                // JPEG：FF D8 FF
                return (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
            }
            if (".png".equals(ext)) {
                // PNG：89 50 4E 47（.PNG）
                return (head[0] & 0xFF) == 0x89 && head[1] == 0x50 && head[2] == 0x4E && head[3] == 0x47;
            }
            if (".gif".equals(ext)) {
                // GIF8
                return head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8';
            }
            if (".bmp".equals(ext)) {
                // BM
                return head[0] == 'B' && head[1] == 'M';
            }
            if (".webp".equals(ext)) {
                // RIFF....WEBP
                return head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                        && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P';
            }
            return false;
        } catch (IOException e) {
            log.error("读取上传文件头失败", e);
            return false;
        }
    }
}
