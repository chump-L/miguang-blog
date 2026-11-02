package com.miguang.blog.service.impl;

import com.miguang.blog.common.BlogException;
import com.miguang.blog.entity.User;
import com.miguang.blog.mapper.UserMapper;
import com.miguang.blog.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

/**
 * 用户 / 登录业务实现
 * <p>
 * 密码存储方案（对齐 Halo / mblog 等成熟博客的做法）：
 * <ul>
 *   <li>新密码一律 BCrypt 加盐哈希（自带随机盐，抗彩虹表 / 抗 GPU 爆破）；</li>
 *   <li>历史库里的 MD5 摘要在下次登录校验通过后自动升级为 BCrypt，
 *       无需用户做任何迁移操作。</li>
 * </ul>
 * 初始账号 admin / 123456，上线后请立即修改。
 */
@Service
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    /** BCrypt 编码器：线程安全，全局共用一个实例 */
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    @Autowired
    private UserMapper userMapper;

    @Override
    public User login(String username, String password) {
        if (username == null || password == null) {
            return null;
        }
        User user = userMapper.selectByUsername(username.trim());
        if (user == null) {
            log.warn("登录失败：用户名 {} 不存在", username);
            return null;
        }
        boolean ok = matches(password, user.getPassword());
        if (!ok) {
            log.warn("登录失败：用户 {} 密码错误", username);
            return null;
        }
        // 旧 MD5 摘要自动升级为 BCrypt —— 用户无感知，只发生这一次
        if (!isBcrypt(user.getPassword())) {
            String upgraded = encode(password);
            User update = new User();
            update.setId(user.getId());
            update.setPassword(upgraded);
            userMapper.update(update);
            user.setPassword(upgraded);
            log.info("用户 {} 的密码摘要已从 MD5 升级为 BCrypt", username);
        }
        log.info("用户 {} 登录成功", username);
        return user;
    }

    @Override
    public User getById(Integer id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BlogException(404, "用户不存在");
        }
        return user;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateProfile(User user) {
        if (user.getId() == null) {
            throw new BlogException("缺少用户 id");
        }
        // 资料更新不允许改密码，密码走 changePassword
        user.setPassword(null);
        return userMapper.update(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean changePassword(Integer userId, String oldPwd, String newPwd) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BlogException("用户不存在");
        }
        if (!matches(oldPwd, user.getPassword())) {
            throw new BlogException("原密码不正确");
        }
        if (newPwd == null || newPwd.trim().length() < 6) {
            throw new BlogException("新密码至少 6 位");
        }
        User update = new User();
        update.setId(userId);
        update.setPassword(encode(newPwd.trim()));
        userMapper.update(update);
        log.info("用户 id={} 修改密码成功", userId);
        return true;
    }

    /* ==================== 密码哈希工具 ==================== */

    /** BCrypt 加盐哈希（新密码统一走这里） */
    public static String encode(String raw) {
        return BCRYPT.encode(raw);
    }

    /**
     * 校验密码：按库里摘要的格式自动选择算法。
     * BCrypt 哈希以 $2a$ / $2b$ / $2y$ 开头，其余按历史 MD5 处理。
     */
    public static boolean matches(String raw, String stored) {
        if (raw == null || stored == null) {
            return false;
        }
        if (isBcrypt(stored)) {
            return BCRYPT.matches(raw, stored);
        }
        return md5(raw).equalsIgnoreCase(stored);
    }

    private static boolean isBcrypt(String stored) {
        return stored != null && stored.startsWith("$2");
    }

    /**
     * 历史 MD5 摘要（仅用于兼容旧数据校验，不再用于新密码）
     */
    public static String md5(String raw) {
        return DigestUtils.md5DigestAsHex(raw.getBytes(StandardCharsets.UTF_8));
    }
}
