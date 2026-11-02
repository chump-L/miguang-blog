package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Result;
import com.miguang.blog.entity.Photo;
import com.miguang.blog.service.PhotoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 后台照片墙管理：新增、查询、编辑、删除
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/photo")
public class AdminPhotoController {

    @Autowired
    private PhotoService photoService;

    @GetMapping("/list")
    public String list(Model model) {
        model.addAttribute("photos", photoService.listAll());
        return "admin/photo-list";
    }

    @PostMapping("/save")
    @ResponseBody
    public Result<Object> save(Photo photo) {
        if (photo.getId() == null) {
            photoService.save(photo);
            return Result.ok("照片已添加", null);
        }
        photoService.update(photo);
        return Result.ok("照片信息已更新", null);
    }

    @GetMapping("/get")
    @ResponseBody
    public Result<Photo> get(@RequestParam Integer id) {
        return Result.ok(photoService.getById(id));
    }

    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        photoService.delete(id);
        return Result.ok("照片已删除", null);
    }
}
