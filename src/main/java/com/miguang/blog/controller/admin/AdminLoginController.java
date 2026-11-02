package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Constants;
import com.miguang.blog.common.Result;
import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.entity.User;
import com.miguang.blog.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 后台登录 / 注销
 * <p>
 * 自带防爆破锁定：同一「用户名 + IP」连续失败 5 次后锁定 15 分钟，
 * 参考 Halo 等成熟博客的登录保护策略（本机内存实现，单实例部署够用）。
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}")
public class AdminLoginController {

    /** 连续失败几次后锁定 */
    private static final int MAX_ATTEMPTS = 5;
    /** 锁定时长（毫秒） */
    private static final long LOCK_MILLIS = 15 * 60 * 1000L;

    /** key = username|ip，value = 失败计数与锁定截止时间 */
    private static final Map<String, Attempt> ATTEMPTS = new ConcurrentHashMap<String, Attempt>();

    private static class Attempt {
        volatile int failures;
        volatile long lockUntil;
    }

    @Autowired
    private UserService userService;

    @Autowired
    private SiteProperties siteProperties;

    /** 登录页 */
    @GetMapping("/login")
    public String loginPage() {
        return "admin/login";
    }

    /** 登录校验（AJAX） */
    @PostMapping("/doLogin")
    @ResponseBody
    public Result<User> doLogin(@RequestParam String username,
                                @RequestParam String password,
                                @RequestParam(required = false) String remember,
                                HttpServletRequest request) {
        String key = (username == null ? "" : username.trim().toLowerCase())
                + "|" + clientIp(request);

        // 锁定检查：锁定期内无论密码对错一律拒绝，不给爆破者试探机会
        Attempt attempt = ATTEMPTS.get(key);
        long now = System.currentTimeMillis();
        if (attempt != null && attempt.lockUntil > now) {
            long remainMin = (attempt.lockUntil - now) / 60000L + 1;
            return Result.fail("失败次数过多，账号已临时锁定，请约 " + remainMin + " 分钟后再试");
        }

        User user = userService.login(username, password);
        if (user == null) {
            recordFailure(key, attempt);
            return Result.fail("用户名或密码错误");
        }
        ATTEMPTS.remove(key);
        // 不把密码放进 Session
        user.setPassword(null);
        // 会话固定防护：登录成功就换一个全新 Session（旧的作废），
        // 攻击者预埋的 JSESSIONID 立即失效，杜绝"拿到旧 ID 等于拿到登录态"
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession session = request.getSession();
        session.setAttribute(Constants.SESSION_USER, user);
        session.setMaxInactiveInterval(60 * 60 * 2);   // 2 小时
        return Result.ok("登录成功", user);
    }

    private void recordFailure(String key, Attempt attempt) {
        if (attempt == null) {
            attempt = new Attempt();
            Attempt prev = ATTEMPTS.putIfAbsent(key, attempt);
            if (prev != null) {
                attempt = prev;
            }
        }
        synchronized (attempt) {
            attempt.failures++;
            if (attempt.failures >= MAX_ATTEMPTS) {
                attempt.lockUntil = System.currentTimeMillis() + LOCK_MILLIS;
                attempt.failures = 0;   // 锁定期过后重新计数
            }
        }
    }

    /** 取真实客户端 IP（信任反向代理头的场景按部署环境自行调整） */
    private String clientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.trim().isEmpty()) {
            int comma = ip.indexOf(',');
            return comma > 0 ? ip.substring(0, comma).trim() : ip.trim();
        }
        return request.getRemoteAddr();
    }

    /** 注销 */
    @GetMapping("/logout")
    public String logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(Constants.SESSION_USER);
            session.invalidate();
        }
        return "redirect:" + siteProperties.getAdminBase() + "/login";
    }
}
