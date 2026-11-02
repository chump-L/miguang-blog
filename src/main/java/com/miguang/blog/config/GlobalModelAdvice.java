package com.miguang.blog.config;

import com.miguang.blog.common.Constants;
import com.miguang.blog.entity.User;
import com.miguang.blog.service.BlogService;
import com.miguang.blog.service.CategoryService;
import com.miguang.blog.service.CommentService;
import com.miguang.blog.service.MessageService;
import com.miguang.blog.service.MusicService;
import com.miguang.blog.service.impl.SiteStatsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import javax.servlet.http.HttpServletRequest;
import java.util.Date;

/**
 * 把站点信息、导航分类这些"每个页面都要用"的数据统一塞进 Model，
 * 免得每个 Controller 都重复写一遍。
 */
@ControllerAdvice
public class GlobalModelAdvice {

    @Autowired
    private SiteProperties siteProperties;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private BlogService blogService;
    @Autowired
    private CommentService commentService;
    @Autowired
    private MessageService messageService;
    @Autowired
    private MusicService musicService;
    @Autowired
    private SiteStatsService siteStatsService;
    @Autowired
    private com.miguang.blog.service.ConfigService configService;

    @ModelAttribute
    public void injectCommon(HttpServletRequest request, ModelMap model) {
        applyCommon(request, model);
    }

    /**
     * 全局变量注入的核心逻辑单独暴露：全局异常处理器渲染 error.html 时
     * 也要用同一份布局片段（header/footer 引用 site、navCategories 等），
     * 而 @ControllerAdvice 的 @ModelAttribute 不会作用于异常处理视图，
     * 必须由 GlobalExceptionHandler 手动补一份。
     */
    public void applyCommon(HttpServletRequest request, ModelMap model) {
        model.addAttribute("site", siteProperties);
        model.addAttribute("navCategories", categoryService.listAll());
        model.addAttribute("currentUri", request.getRequestURI());
        model.addAttribute("now", new Date());

        // 后台路径前缀 + CSRF token：后台模板拼链接、AJAX 带头都用它们
        model.addAttribute("adminBase", siteProperties.getAdminBase());
        model.addAttribute("csrfToken", CsrfInterceptor.currentToken(request.getSession()));

        // 页脚站点统计（文章数 / 总阅读量 / 评论 / 留言，走 Caffeine 缓存）
        model.addAttribute("siteStats", siteStatsService.siteStats());

        // 打赏二维码（后台系统设置里配置，文章页的"打赏"卡片用；留空则不显示按钮）
        model.addAttribute("rewardWechat", configService.get(com.miguang.blog.service.ConfigService.KEY_REWARD_WECHAT, ""));
        model.addAttribute("rewardAlipay", configService.get(com.miguang.blog.service.ConfigService.KEY_REWARD_ALIPAY, ""));
        // 评论先审后显开关（前台评论框提示用）
        model.addAttribute("commentAudit", configService.get(com.miguang.blog.service.ConfigService.KEY_COMMENT_AUDIT, "0"));
        model.addAttribute("siteNotice", configService.get(com.miguang.blog.service.ConfigService.KEY_SITE_NOTICE, ""));
        // 第三方统计代码（后台配置，前台页脚前原样注入；留空不输出）
        model.addAttribute("analyticsCode", configService.get(com.miguang.blog.service.ConfigService.KEY_ANALYTICS, ""));

        // 侧栏数据：热门文章 / 标签云 / 最新评论，所有页面共用
        model.addAttribute("hotList", blogService.hot(5));
        model.addAttribute("tagCloud", blogService.tagCloud());
        model.addAttribute("recentComments", commentService.recent(5));

        // 播放列表也放全局，这样每页左下角的小播放器都能用
        model.addAttribute("playlist", musicService.listAll());

        // 后台页面右上角显示当前登录人
        Object user = request.getSession().getAttribute(Constants.SESSION_USER);
        if (user instanceof User) {
            model.addAttribute("loginUser", user);
            model.addAttribute("isAdmin", Boolean.TRUE);
            // 后台侧栏"评论 / 留言"菜单的未读徽标（借鉴 mblog 的 BadgesCount）
            model.addAttribute("unreadComments", commentService.unreadCount());
            model.addAttribute("unreadMessages", messageService.unreadCount());
        } else {
            model.addAttribute("isAdmin", Boolean.FALSE);
        }
    }
}
