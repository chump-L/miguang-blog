package com.miguang.blog.service;

import com.miguang.blog.entity.FriendLink;

import java.util.List;

/**
 * 友链业务接口
 */
public interface FriendLinkService {

    List<FriendLink> listAll();

    /** 前台展示：仅已上架的友链 */
    List<FriendLink> listVisible();

    /** 访客在线申请友链（落库为待审状态，含格式/重复校验） */
    int apply(FriendLink link);

    /** 审核状态切换：1 上架 / 0 下架或待审 */
    int setStatus(Integer id, Integer status);

    FriendLink getById(Integer id);

    int save(FriendLink friendLink);

    int update(FriendLink friendLink);

    int delete(Integer id);
}
