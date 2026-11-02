package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Constants;
import com.miguang.blog.common.Result;
import com.miguang.blog.entity.User;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.UserService;
import com.miguang.blog.service.impl.VisitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.Map;

/**
 * 后台首页（仪表盘）与个人资料
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}")
public class AdminIndexController {

    @Autowired
    private BlogService blogService;
    @Autowired
    private UserService userService;
    @Autowired
    private VisitService visitService;

    /** 仪表盘 */
    @GetMapping({"", "/", "/index"})
    public String index(Model model) {
        model.addAttribute("stats", blogService.dashboard());
        List<Map<String, Object>> trend = visitService.lastDays(7);
        model.addAttribute("visitTrend", trend);
        long maxPv = 1;
        for (Map<String, Object> row : trend) {
            Object pv = row.get("pv");
            if (pv instanceof Long && (Long) pv > maxPv) {
                maxPv = (Long) pv;
            }
        }
        model.addAttribute("visitTrendMax", maxPv);
        return "admin/index";
    }

    /** 个人资料页 */
    @GetMapping("/profile")
    public String profile(Model model, HttpServletRequest request) {
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        model.addAttribute("user", userService.getById(loginUser.getId()));
        return "admin/profile";
    }

    /** 保存资料 */
    @PostMapping("/profile/save")
    @ResponseBody
    public Result<Object> saveProfile(User user, HttpServletRequest request) {
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        user.setId(loginUser.getId());
        userService.updateProfile(user);

        // 同步刷新 Session 中的展示信息
        User fresh = userService.getById(loginUser.getId());
        fresh.setPassword(null);
        request.getSession().setAttribute(Constants.SESSION_USER, fresh);
        return Result.ok("资料已更新", null);
    }

    /** 修改密码 */
    @PostMapping("/password")
    @ResponseBody
    public Result<Object> changePassword(@RequestParam String oldPassword,
                                         @RequestParam String newPassword,
                                         HttpServletRequest request) {
        User loginUser = (User) request.getSession().getAttribute(Constants.SESSION_USER);
        userService.changePassword(loginUser.getId(), oldPassword, newPassword);
        return Result.ok("密码修改成功，请重新登录", null);
    }
}
