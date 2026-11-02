package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Result;
import com.miguang.blog.entity.FriendLink;
import com.miguang.blog.service.FriendLinkService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 后台友链管理：新增、查询、编辑、删除
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/friend")
public class AdminFriendLinkController {

    @Autowired
    private FriendLinkService friendLinkService;

    @GetMapping("/list")
    public String list(Model model) {
        model.addAttribute("links", friendLinkService.listAll());
        return "admin/friend-list";
    }

    @PostMapping("/save")
    @ResponseBody
    public Result<Object> save(FriendLink friendLink) {
        if (friendLink.getId() == null) {
            friendLinkService.save(friendLink);
            return Result.ok("友链已新增", null);
        }
        friendLinkService.update(friendLink);
        return Result.ok("友链已更新", null);
    }

    @GetMapping("/get")
    @ResponseBody
    public Result<FriendLink> get(@RequestParam Integer id) {
        return Result.ok(friendLinkService.getById(id));
    }

    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        friendLinkService.delete(id);
        return Result.ok("友链已删除", null);
    }

    /** 审核状态切换：1 通过上架 / 0 下架 */
    @PostMapping("/status")
    @ResponseBody
    public Result<Object> status(@RequestParam Integer id, @RequestParam Integer status) {
        friendLinkService.setStatus(id, status);
        return Result.ok(status == 1 ? "已通过，友链上架" : "已下架", null);
    }
}
