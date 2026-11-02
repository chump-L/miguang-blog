package com.miguang.blog.controller.admin;

import com.miguang.blog.common.PageResult;
import com.miguang.blog.common.Result;
import com.miguang.blog.entity.Message;
import com.miguang.blog.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 后台留言管理
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/message")
public class AdminMessageController {

    @Autowired
    private MessageService messageService;

    @GetMapping("/list")
    public String list(@RequestParam(defaultValue = "1") Integer page,
                       @RequestParam(defaultValue = "10") Integer size,
                       @RequestParam(required = false) String keyword,
                       Model model) {
        // 进管理页即视为已读：侧栏徽标在本次渲染仍显示旧值，刷新后清零
        messageService.markAllRead();
        PageResult<Message> pageResult = messageService.page(page, size, keyword);
        model.addAttribute("pageResult", pageResult);
        model.addAttribute("keyword", keyword);
        return "admin/message-list";
    }

    /** 管理员回复留言 */
    @PostMapping("/reply")
    @ResponseBody
    public Result<Object> reply(@RequestParam Integer parentId, @RequestParam String content) {
        Message m = new Message();
        m.setParentId(parentId);
        m.setContent(content);
        m.setNickname("博主");
        messageService.add(m);
        return Result.ok("回复成功", null);
    }

    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        messageService.delete(id);
        return Result.ok("留言已删除", null);
    }
}
