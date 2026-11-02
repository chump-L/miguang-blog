package com.miguang.blog.service;

import com.miguang.blog.entity.User;

/**
 * 用户 / 登录业务接口
 */
public interface UserService {

    /**
     * 登录校验
     *
     * @return 校验通过返回用户对象；失败返回 null
     */
    User login(String username, String password);

    User getById(Integer id);

    int updateProfile(User user);

    /** 修改密码：先校验旧密码 */
    boolean changePassword(Integer userId, String oldPwd, String newPwd);
}
