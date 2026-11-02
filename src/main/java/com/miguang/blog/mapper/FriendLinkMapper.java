package com.miguang.blog.mapper;

import com.miguang.blog.entity.FriendLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 友链数据访问
 */
@Mapper
public interface FriendLinkMapper {

    int insert(FriendLink friendLink);

    int update(FriendLink friendLink);

    int deleteById(@Param("id") Integer id);

    FriendLink selectById(@Param("id") Integer id);

    List<FriendLink> selectAll();

    /** 前台展示：仅已上架（status=1） */
    List<FriendLink> selectVisible();

    /** 申请去重：同一 URL（含待审）只允许一条 */
    int countByUrl(@Param("url") String url);
}
