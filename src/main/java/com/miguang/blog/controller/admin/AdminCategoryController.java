package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Result;
import com.miguang.blog.entity.Category;
import com.miguang.blog.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 后台分类管理：新增、查询、编辑、删除
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/category")
public class AdminCategoryController {

    @Autowired
    private CategoryService categoryService;

    @GetMapping("/list")
    public String list(Model model) {
        model.addAttribute("categories", categoryService.listAll());
        return "admin/category-list";
    }

    /** 新增 / 编辑（id 为空即新增） */
    @PostMapping("/save")
    @ResponseBody
    public Result<Object> save(Category category) {
        if (category.getId() == null) {
            categoryService.save(category);
            return Result.ok("分类已新增", null);
        }
        categoryService.update(category);
        return Result.ok("分类已更新", null);
    }

    /** 取单条用于回填编辑表单 */
    @GetMapping("/get")
    @ResponseBody
    public Result<Category> get(@RequestParam Integer id) {
        return Result.ok(categoryService.getById(id));
    }

    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        categoryService.delete(id);
        return Result.ok("分类已删除", null);
    }
}
