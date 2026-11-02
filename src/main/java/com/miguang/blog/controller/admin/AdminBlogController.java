package com.miguang.blog.controller.admin;

import com.miguang.blog.common.Constants;
import com.miguang.blog.common.PageResult;
import com.miguang.blog.common.Result;
import com.miguang.blog.config.SiteProperties;
import com.miguang.blog.entity.Blog;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.CategoryService;
import org.springframework.beans.propertyeditors.CustomDateEditor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 后台博客管理：保存、发表、新增、删除、修改、全局查询、关键字模糊查询、分页、多条件查询
 */
@Controller
@RequestMapping("${miguang.admin-path:admin}/blog")
public class AdminBlogController {

    /** BCrypt 编码器：文章访问密码落库用（线程安全，全局共用一个实例） */
    private static final BCryptPasswordEncoder PW_BCRYPT = new BCryptPasswordEncoder();

    @Autowired
    private BlogService blogService;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private SiteProperties siteProperties;

    /**
     * 表单日期绑定：datetime-local 控件提交 "yyyy-MM-ddTHH:mm" 格式，
     * 不注册编辑器的话 Spring 默认转不了，会直接 400
     */
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(Date.class, new CustomDateEditor(
                new SimpleDateFormat("yyyy-MM-dd'T'HH:mm"), true));
    }

    /**
     * 博客列表：关键字 + 分类 + 状态 + 排序 多条件分页查询
     */
    @GetMapping("/list")
    public String list(@RequestParam(defaultValue = "1") Integer page,
                       @RequestParam(defaultValue = "10") Integer size,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer categoryId,
                       @RequestParam(required = false) Integer published,
                       @RequestParam(defaultValue = "new") String orderBy,
                       Model model) {
        PageResult<Blog> pageResult = blogService.page(page, size, keyword, categoryId, null, null, published, orderBy);
        model.addAttribute("pageResult", pageResult);
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("keyword", keyword);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("published", published);
        model.addAttribute("orderBy", orderBy);
        model.addAttribute("size", size);
        return "admin/blog-list";
    }

    /** 新增页 */
    @GetMapping("/add")
    public String add(Model model) {
        Blog blog = new Blog();
        blog.setPublished(Constants.PUBLISHED);
        blog.setRecommend(0);
        model.addAttribute("blog", blog);
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("mode", "add");
        return "admin/blog-edit";
    }

    /** 编辑页 */
    @GetMapping("/edit/{id}")
    public String edit(@PathVariable Integer id, Model model) {
        Blog blog = blogService.getById(id);
        model.addAttribute("blog", blog);
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("mode", "edit");
        // 密码输入框不回显哈希，编辑页需要知道"是否已设密码"来切换占位提示
        model.addAttribute("hasPassword", blog != null
                && blog.getPassword() != null && !blog.getPassword().trim().isEmpty());
        return "admin/blog-edit";
    }

    /** 保存（新增 / 更新二合一） */
    @PostMapping("/save")
    public String save(Blog blog,
                       @RequestParam(value = "clearPassword", required = false) String clearPassword,
                       RedirectAttributes ra) {
        // 访问密码：库中存 BCrypt 哈希（对齐 Halo 文章加密）。
        // 输入框不回显哈希，所以三种语义：空+未勾选清除=保留原密码；空+勾选=恢复公开；非空=设/改密码
        String rawPw = blog.getPassword() == null ? "" : blog.getPassword().trim();
        if (rawPw.isEmpty()) {
            if (clearPassword != null) {
                blog.setPassword("");          // Mapper 里 NULLIF('') → 置 NULL，恢复公开
            } else {
                blog.setPassword(null);        // update 的 <if password != null> 不更新该列 → 保留原值
            }
        } else if (!rawPw.startsWith("$2")) {
            // 以 $2 开头的值只会是历史哈希原样提交，绝不二次编码（否则密码损坏）
            blog.setPassword(PW_BCRYPT.encode(rawPw));
        }
        // 表单状态值 2 = 定时发布：落库仍是草稿（published=0），
        // 由 PublishScheduler 在 publish_time 到点后自动发布
        boolean schedule = blog.getPublished() != null && blog.getPublished() == 2 && blog.getPublishTime() != null;
        if (blog.getPublished() != null && blog.getPublished() == 2) {
            blog.setPublished(0);
            if (blog.getPublishTime() == null) {
                ra.addFlashAttribute("msg", "未选择发布时间，已按草稿保存");
            }
        }
        if (blog.getId() == null) {
            blogService.save(blog);
            ra.addFlashAttribute("msg", "博客《" + blog.getTitle() + "》已保存");
        } else {
            blogService.update(blog);
            ra.addFlashAttribute("msg", "博客《" + blog.getTitle() + "》已更新");
        }
        // 非定时保存要清掉可能残留的定时时间，否则草稿会被到期任务误发布
        if (!schedule) {
            blogService.clearSchedule(blog.getId());
        }
        // SEO 自检：正文里没有 alt 的图片数（对齐 Hugo 博客工具链的内容健康检查思路）
        int[] imgStat = countImages(blog.getContent());
        if (imgStat[1] > 0) {
            ra.addFlashAttribute("msg", "《" + blog.getTitle() + "》已保存。提示：有 "
                    + imgStat[1] + "/" + imgStat[0] + " 张图片缺少 alt 描述，不利于 SEO");
        }
        return "redirect:" + siteProperties.getAdminBase() + "/blog/list";
    }

    /** 统计正文中 img 总数与缺 alt 数量 */
    private int[] countImages(String content) {
        int[] stat = {0, 0};
        if (content == null || content.isEmpty()) {
            return stat;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("<img\\b[^>]*>", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(content);
        while (m.find()) {
            stat[0]++;
            if (!java.util.regex.Pattern.compile("alt\\s*=", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(m.group()).find()) {
                stat[1]++;
            }
        }
        return stat;
    }

    /** 移入回收站（软删除，AJAX） */
    @PostMapping("/delete")
    @ResponseBody
    public Result<Object> delete(@RequestParam Integer id) {
        blogService.moveToRecycle(id);
        return Result.ok("已移入回收站，可在回收站恢复", null);
    }

    /** 回收站列表 */
    @GetMapping("/recycle")
    public String recycle(@RequestParam(defaultValue = "1") Integer page,
                          @RequestParam(defaultValue = "10") Integer size,
                          Model model) {
        PageResult<Blog> pageResult = blogService.page(page, size, null, null, null, null, null, "new", 1);
        model.addAttribute("pageResult", pageResult);
        return "admin/blog-recycle";
    }

    /** 从回收站恢复 */
    @PostMapping("/restore")
    @ResponseBody
    public Result<Object> restore(@RequestParam Integer id) {
        blogService.restoreFromRecycle(id);
        return Result.ok("已恢复", null);
    }

    /** 彻底删除（回收站内，连带评论，不可恢复） */
    @PostMapping("/purge")
    @ResponseBody
    public Result<Object> purge(@RequestParam Integer id) {
        blogService.delete(id);
        return Result.ok("已彻底删除", null);
    }

    /** 快捷切换推荐状态 */
    @PostMapping("/recommend")
    @ResponseBody
    public Result<Object> recommend(@RequestParam Integer id, @RequestParam Integer recommend) {
        Blog blog = new Blog();
        blog.setId(id);
        blog.setRecommend(recommend);
        blogService.update(blog);
        return Result.ok(recommend == 1 ? "已设为推荐" : "已取消推荐", null);
    }
}
