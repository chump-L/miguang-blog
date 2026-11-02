package com.miguang.blog.common;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.Arrays;

/**
 * MP3 标签解析：从音频文件里读出 歌名 / 歌手 / 内嵌封面。
 * 支持 ID3v2.2 / v2.3 / v2.4 与文件尾部 ID3v1 兜底；解析失败一律返回空串，
 * 由调用方回退到「按文件名解析」。
 */
public final class Mp3Util {

    private Mp3Util() {
    }

    /** 解析结果：title / artist 可能为空串，coverData 为 null 表示无内嵌封面 */
    public static class Tags {
        public String title = "";
        public String artist = "";
        public byte[] coverData;   // APIC 帧的图片字节
        public String coverExt;    // jpg / png
    }

    /**
     * 解析 mp3 的标签。整个方法永不抛异常——任何一步出错就跳到下一级兜底。
     */
    public static Tags parse(java.io.File file) {
        Tags t = new Tags();
        try {
            parseId3v2(file, t);
        } catch (Exception ignore) {
        }
        if (isEmpty(t.title) || isEmpty(t.artist)) {
            try {
                parseId3v1(file, t);
            } catch (Exception ignore) {
            }
        }
        return t;
    }

    /**
     * 按文件名解析「歌名 - 歌手.mp3」约定。识别不了的返回 title=去扩展名的全名、artist=""。
     */
    public static String[] fromFileName(String fileName) {
        String base = fileName == null ? "" : fileName.trim();
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        base = base.trim();
        int sep = base.indexOf(" - ");
        if (sep > 0 && sep < base.length() - 3) {
            return new String[]{base.substring(0, sep).trim(), base.substring(sep + 3).trim()};
        }
        // 单个「-」两侧都有内容也认
        sep = base.indexOf('-');
        if (sep > 0 && sep < base.length() - 1) {
            return new String[]{base.substring(0, sep).trim(), base.substring(sep + 1).trim()};
        }
        return new String[]{base, ""};
    }

    /* ==================== ID3v2 ==================== */

    private static void parseId3v2(java.io.File file, Tags t) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (raf.length() < 10) {
                return;
            }
            byte[] head = new byte[10];
            raf.readFully(head);
            if (head[0] != 'I' || head[1] != 'D' || head[2] != '3') {
                return;
            }
            int major = head[3] & 0xFF;
            int flags = head[5] & 0xFF;
            long tagSize = syncsafe(head, 6); // 不含 10 字节头
            byte[] body = new byte[(int) Math.min(tagSize, raf.length() - 10)];
            raf.readFully(body);

            int pos = 0;
            // 扩展头（v2.3/v2.4）：跳过
            if ((flags & 0x40) != 0 && body.length >= 4) {
                int extSize = major >= 4 ? (int) syncsafe(body, 0) : be32(body, 0) + 4;
                pos += extSize;
            }

            while (pos + (major <= 2 ? 6 : 10) <= body.length) {
                String id;
                int size;
                if (major <= 2) {
                    id = ascii(body, pos, 3);
                    size = ((body[pos + 3] & 0xFF) << 16) | ((body[pos + 4] & 0xFF) << 8) | (body[pos + 5] & 0xFF);
                    pos += 6;
                } else {
                    id = ascii(body, pos, 4);
                    size = major >= 4 ? (int) syncsafe(body, pos + 4) : be32(body, pos + 4);
                    pos += 10;
                    if (size <= 0 || size > body.length - pos) {
                        break; // 坏帧，停止
                    }
                }
                if (major <= 2 && (size <= 0 || size > body.length - pos)) {
                    break;
                }
                byte[] data = Arrays.copyOfRange(body, pos, pos + size);
                pos += size;
                if (id.isEmpty() || !Character.isLetter(id.charAt(0))) {
                    break; // 进入填充区
                }

                switch (id) {
                    case "TIT2": case "TT2":
                        if (isEmpty(t.title)) t.title = decodeText(data);
                        break;
                    case "TPE1": case "TP1":
                        if (isEmpty(t.artist)) t.artist = decodeText(data);
                        break;
                    case "APIC": case "PIC":
                        if (t.coverData == null) decodePicture(id, data, t);
                        break;
                    default:
                        break;
                }
                if (!isEmpty(t.title) && !isEmpty(t.artist) && t.coverData != null) {
                    break; // 都拿到了，提前结束
                }
            }
        }
    }

    /** 文本帧：首字节是编码声明 */
    private static String decodeText(byte[] data) {
        if (data == null || data.length < 2) {
            return "";
        }
        int enc = data[0] & 0xFF;
        byte[] text = Arrays.copyOfRange(data, 1, data.length);
        String s;
        switch (enc) {
            case 0:  s = new String(text, Charset.forName("ISO-8859-1")); break;
            case 1:  s = decodeUtf16Bom(text); break;
            case 2:  s = new String(text, Charset.forName("UTF-16BE")); break;
            case 3:  s = new String(text, java.nio.charset.StandardCharsets.UTF_8); break;
            default: s = new String(text, java.nio.charset.StandardCharsets.UTF_8);
        }
        s = s.replace("\0", " ").trim();
        s = s.split("//")[0].trim(); // 多人合作「A//B」只取第一人
        return fixMojibake(s);
    }

    private static String decodeUtf16Bom(byte[] b) {
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) {
            return new String(b, 2, b.length - 2, Charset.forName("UTF-16LE"));
        }
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) {
            return new String(b, 2, b.length - 2, Charset.forName("UTF-16BE"));
        }
        return new String(b, Charset.forName("UTF-16"));
    }

    /** 图片帧：编码 + mime(或 3 字节格式) + 图片类型 + 描述 + 图片数据 */
    private static void decodePicture(String frameId, byte[] d, Tags t) {
        try {
            int p = 0;
            int enc = d[p] & 0xFF;
            p++;
            String mime;
            if ("PIC".equals(frameId)) { // v2.2：3 字符格式名
                mime = ascii(d, p, 3).toLowerCase();
                p += 3;
                if (mime.contains("png")) mime = "image/png";
                else mime = "image/jpeg";
            } else {
                int end = p;
                while (end < d.length && d[end] != 0) end++;
                mime = ascii(d, p, end - p).toLowerCase();
                p = end + 1;
            }
            p++;              // picture type
            // 描述：按编码找终止符
            if (enc == 1 || enc == 2) {
                while (p + 1 < d.length && !(d[p] == 0 && d[p + 1] == 0)) p += 2;
                p += 2;
            } else {
                while (p < d.length && d[p] != 0) p++;
                p++;
            }
            if (p < d.length && d.length - p > 128) {
                t.coverData = Arrays.copyOfRange(d, p, d.length);
                t.coverExt = mime.contains("png") ? "png" : "jpg";
            }
        } catch (Exception ignore) {
        }
    }

    /* ==================== ID3v1（文件尾 128 字节） ==================== */

    private static void parseId3v1(java.io.File file, Tags t) throws IOException {
        if (file.length() < 128) {
            return;
        }
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(file.length() - 128);
            byte[] b = new byte[128];
            raf.readFully(b);
            if (b[0] != 'T' || b[1] != 'A' || b[2] != 'G') {
                return;
            }
            if (isEmpty(t.title)) {
                t.title = v1String(b, 3, 30);
            }
            if (isEmpty(t.artist)) {
                t.artist = v1String(b, 33, 30);
            }
        }
    }

    /** v1 无编码声明：常见为 GBK（中文圈），UTF-8 失败时按 GBK 解 */
    private static String v1String(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && b[end] != 0) end++;
        String s = new String(b, off, end - off, java.nio.charset.StandardCharsets.UTF_8).trim();
        if (s.indexOf('\uFFFD') >= 0) {
            s = new String(b, off, end - off, Charset.forName("GBK")).trim();
        }
        return fixMojibake(s);
    }

    /** ISO-8859-1 装进来的中文（把 GBK 字节认成 Latin1 的老标签）尝试还原 */
    private static String fixMojibake(String s) {
        if (!isEmpty(s) && s.chars().anyMatch(c -> c >= 0x80 && c <= 0xFF) && !s.chars().anyMatch(c -> c > 0x4E00 && c < 0x9FFF)) {
            try {
                byte[] raw = s.getBytes(Charset.forName("ISO-8859-1"));
                String gbk = new String(raw, Charset.forName("GBK"));
                if (!gbk.contains("\uFFFD") && gbk.chars().anyMatch(c -> c > 0x4E00 && c < 0x9FFF)) {
                    return gbk.trim();
                }
            } catch (Exception ignore) {
            }
        }
        return s;
    }

    /* ==================== 小工具 ==================== */

    private static long syncsafe(byte[] b, int off) {
        return ((b[off] & 0x7FL) << 21) | ((b[off + 1] & 0x7FL) << 14)
                | ((b[off + 2] & 0x7FL) << 7) | (b[off + 3] & 0x7FL);
    }

    private static int be32(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static String ascii(byte[] b, int off, int len) {
        if (off < 0 || off + len > b.length) {
            return "";
        }
        StringBuilder sb = new StringBuilder(len);
        for (int i = off; i < off + len; i++) {
            char c = (char) (b[i] & 0xFF);
            if (c == 0) break;
            sb.append(c);
        }
        return sb.toString().trim();
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** 测试/调试入口：java Mp3Util 文件.mp3 */
    public static void main(String[] args) throws Exception {
        Tags t = parse(new java.io.File(args[0]));
        System.out.println("title=" + t.title);
        System.out.println("artist=" + t.artist);
        System.out.println("cover=" + (t.coverData == null ? "无" : t.coverExt + " " + t.coverData.length + "B"));
        String[] fn = fromFileName(new java.io.File(args[0]).getName());
        System.out.println("filename→title=" + fn[0] + ", artist=" + fn[1]);
    }
}
