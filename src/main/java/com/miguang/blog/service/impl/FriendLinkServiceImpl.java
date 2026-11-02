package com.miguang.blog.service.impl;

import com.miguang.blog.common.BlogException;
import com.miguang.blog.entity.FriendLink;
import com.miguang.blog.mapper.FriendLinkMapper;
import com.miguang.blog.service.FriendLinkService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

/**
 * 友链业务实现
 */
@Service
public class FriendLinkServiceImpl implements FriendLinkService {

    @Autowired
    private FriendLinkMapper friendLinkMapper;

    @Override
    public List<FriendLink> listAll() {
        return friendLinkMapper.selectAll();
    }

    @Override
    public List<FriendLink> listVisible() {
        return friendLinkMapper.selectVisible();
    }

    /**
     * 访客在线申请：落库为待审（status=0），博主后台审核通过后才在前台展示。
     * 校验同后台 save，另外要求 URL 合法且未申请过（含待审与已上架）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int apply(FriendLink link) {
        if (link.getName() == null || link.getName().trim().isEmpty()) {
            throw new BlogException("站点名称不能为空");
        }
        if (link.getDescription() == null || link.getDescription().trim().isEmpty()) {
            throw new BlogException("站点描述不能为空");
        }
        String url = link.getUrl() == null ? "" : link.getUrl().trim();
        if (!url.matches("https?://[\\w.-]+(:\\d+)?(/.*)?")) {
            throw new BlogException("站点地址要以 http(s):// 开头");
        }
        link.setUrl(url);
        if (link.getName().length() > 50 || url.length() > 255) {
            throw new BlogException("站点名称或地址过长");
        }
        if (friendLinkMapper.countByUrl(url) > 0) {
            throw new BlogException("这个站点已经在申请或交换列表里啦");
        }
        link.setName(link.getName().trim());
        if (link.getLogo() != null && link.getLogo().trim().isEmpty()) {
            link.setLogo(null);
        }
        link.setSortOrder(0);
        link.setStatus(0);
        link.setCreateTime(new Date());
        return friendLinkMapper.insert(link);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int setStatus(Integer id, Integer status) {
        if (id == null || status == null || (status != 0 && status != 1)) {
            throw new BlogException("参数不合法");
        }
        FriendLink link = new FriendLink();
        link.setId(id);
        link.setStatus(status);
        return friendLinkMapper.update(link);
    }

    @Override
    public FriendLink getById(Integer id) {
        FriendLink link = friendLinkMapper.selectById(id);
        if (link == null) {
            throw new BlogException(404, "友情链接不存在");
        }
        return link;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int save(FriendLink friendLink) {
        if (friendLink.getName() == null || friendLink.getName().trim().isEmpty()) {
            throw new BlogException("站点名称不能为空");
        }
        if (friendLink.getUrl() == null || friendLink.getUrl().trim().isEmpty()) {
            throw new BlogException("站点地址不能为空");
        }
        if (friendLink.getSortOrder() == null) {
            friendLink.setSortOrder(0);
        }
        friendLink.setCreateTime(new Date());
        return friendLinkMapper.insert(friendLink);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int update(FriendLink friendLink) {
        if (friendLink.getId() == null) {
            throw new BlogException("缺少友链 id");
        }
        return friendLinkMapper.update(friendLink);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(Integer id) {
        return friendLinkMapper.deleteById(id);
    }
}
