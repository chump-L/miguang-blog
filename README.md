# 觅光 · 个人博客

> 于无声处听惊雷，于暗夜里觅微光

一个完整的前后端一体个人博客系统：SpringBoot 2.7 + MyBatis + Thymeleaf + H2/MySQL。
前台 11 个页面 + 后台 9 个管理页面，开箱即跑，不装数据库也能用。

---

## 一、技术栈

| 层次 | 选型 | 说明 |
|---|---|---|
| 语言 | Java 8 | 与 JDK 1.8 完全兼容 |
| 框架 | SpringBoot 2.7.18 | 2.x 系列最终版（2.3.4 已 EOL，2026-11 升级） |
| 持久层 | MyBatis 2.3.1 + PageHelper 1.4.7 | XML 映射，物理分页 |
| 模板 | Thymeleaf 3 | 服务端渲染，SEO 友好 |
| 缓存 | Caffeine | 热门/推荐/标签云/导航分类，10 分钟过期 |
| 数据库 | MySQL 5.7 / 8（默认）/ H2 | 双 profile 一键切换 |
| 前端 | 原生 CSS + 原生 JS | 无构建、无框架依赖 |
| 特效 | Canvas 雪花 + Live2D 看板娘 | 全部本地化，离线可用 |

---

## 二、快速开始

### 环境要求
- JDK 8+（已用 JDK 1.8.0_152 验证）
- Maven 3.6+（已用 3.9.3 验证）
- MySQL 5.7+（默认 profile 需要；不想装库请看下面「切换到 H2」）

### 首次运行（MySQL）

```bash
# 1. 建库 + 建表 + 预置管理员（只需要执行一次）
mysql -uroot -p < sql/miguang_mysql.sql

# 2. 构建启动
./build.sh clean      # 清理后重新编译打包
./build.sh run        # 打包并前台启动
```

表结构本身由程序启动时读取 `db/schema-mysql.sql` 自动维护，全部 `CREATE TABLE IF NOT EXISTS`，
重复启动不会清数据。文章 / 评论 / 留言等演示内容在**首次启动时**由 `DataSeeder` 按空表判断灌入，
之后你在后台加的内容不会被覆盖。

### 运行

```bash
cd miguang-blog

# 方式一：用自带的构建脚本（Windows Git Bash 下推荐）
./build.sh clean      # 清理后重新编译打包
./build.sh run        # 打包并前台启动
./build.sh start      # 打包并后台启动（日志写 logs/app.log）
./build.sh stop       # 停掉后台进程

# 方式二：标准 Maven 命令
mvn clean package
java -jar target/miguang-blog.jar --server.port=8080
```

启动后访问：**http://localhost:8080**

### 默认账号

| 入口 | 地址 | 账号 | 密码 |
|---|---|---|---|
| 前台 | http://localhost:8080 | — | — |
| 后台 | http://localhost:8080/admin/login | `admin` | `123456` |
| H2 控制台 | http://localhost:8080/h2-console | `sa` | 空 |

> H2 控制台只在 `h2` profile 下开启。用 H2 时 JDBC URL 填：`jdbc:h2:file:./data/miguangdb`

### 安全机制（对齐 Halo / mblog 的做法）

| 机制 | 说明 |
|---|---|
| BCrypt 密码哈希 | 新密码一律 BCrypt 加盐哈希；历史库里的 MD5 摘要在下次登录成功后**自动升级**，无需手动迁移 |
| 登录防爆破 | 同一「用户名 + IP」连续失败 5 次锁定 15 分钟（内存实现，重启清零） |
| 管理端 CSRF | 每会话一个 token，后台写请求（POST/PUT/DELETE）必须带 `X-CSRF-Token` 头或 `_csrf` 字段，不符 403 |
| 上传魔数校验 | 后缀之外再校验文件头（JPEG/PNG/GIF/BMP/WEBP），改名的脚本/HTML 会被拒收 |
| 上传落盘修复 | `transferTo()` 前强制转绝对路径，避免文件写进 Tomcat 临时目录 |
| 点赞去重 | 同一会话对同一篇博客只能赞一次 |
| 评论 / 留言限流 | 同一会话两次发言至少间隔 10 秒 |
| XSS 防护 | 评论 / 留言入库前 HTML 转义，博客正文 `sanitizeRichText` 白名单消毒 |
| 会话固定防护 | 登录成功即作废旧 Session、颁发全新 Session ID，预埋的 JSESSIONID 无法继承登录态 |
| 安全响应头 | `X-Content-Type-Options: nosniff`、`X-Frame-Options: SAMEORIGIN`、`Referrer-Policy`，全局 Filter 下发 |
| 阅读量去重 | 同一会话对同一篇文章只计一次阅读，反复刷新不刷量 |
| 草稿箱保护 | 未发布文章只有登录管理员可见，访客直链访问一律 404（对齐 Halo 草稿箱语义）；后台列表对草稿提供「预览」入口 |
| slug 唯一索引 | `uk_blog_slug` 数据库层兜底 `/post/{slug}` 不重号（NULL 不受限） |

### 性能与 SEO

| 项 | 说明 |
|---|---|
| Caffeine 缓存 | 热门 / 推荐 / 标签云 / 导航分类 / 站点统计 5 组缓存，10 分钟过期，后台写操作自动失效 |
| gzip 压缩 | HTML/CSS/JS/JSON 大于 1KB 自动 gzip，文本体积降 60%+ |
| 静态资源缓存 | css/js/img 及上传图片浏览器缓存 1 天 |
| SEO | 详情页 meta description / og:type=article / og:description 使用文章摘要（无摘要回落站点 slogan）；配置 `miguang.site-url` 后输出 og:url / og:image（文章封面）/ canonical，社交平台分享有缩略图卡片；sitemap 优先输出 slug 链接 |
| 站点统计 | 页脚展示文章数 / 总阅读量 / 评论 / 留言数（对齐 Halo 统计插件，走缓存）；后台仪表盘展示近 7 日 PV / UV 访问趋势图 |
| 邮件通知 | 可选：配置 `spring.mail.host` 后，访客评论 / 留言自动异步邮件提醒站长；不配置则功能静默关闭 |
| RSS 全文 | RSS 订阅源输出 `content:encoded` 全文，阅读器内直接读完，不用跳回网站 |

### 后台路径可配置

`application.yml` 里 `miguang.admin-path`（默认 `admin`，启动级配置，改后需重启）：

```yaml
miguang:
  admin-path: my-secret     # 后台变成 /my-secret/login，拦截器/控制器/模板链接全部自动跟随
```

也可以启动时覆盖：`java -jar miguang-blog.jar --miguang.admin-path=my-secret`

### 文章自定义 slug

文章编辑页新增「自定义链接」字段（只允许小写字母、数字、连字符）：

- 填了 slug 的文章可通过 `/post/{slug}` 访问（如 `/post/springboot-tips`），sitemap 同步输出漂亮链接；
- 留空走默认 `/blog/{id}`；slug 全站唯一，占用会返回可读提示。

### 缓存

热门文章、推荐位、标签云、导航分类走 Caffeine 进程内缓存（10 分钟过期，上限 100 条），
后台文章 / 分类变动时自动整体失效。数据查询次数显著下降，页面渲染不再每次打库。

---

## 三、功能一览

### 前台（11 个页面）

| 页面 | 路径 | 说明 |
|---|---|---|
| 首页 | `/` | Hero 区 + 文章列表 + 最新/最热排序 + 分页 |
| 搜索 | `/search` | 标题/摘要/正文/标签全字段模糊搜索 |
| 文章详情 | `/blog/{id}` | 正文渲染 + 楼中楼评论 + 上下篇 + 相关推荐 |
| 分类总览 | `/categories` | 全部分类卡片 |
| 分类详情 | `/category/{id}` | 该分类下文章 |
| 标签云 | `/tags` | 标签云 + 按标签筛选 |
| 时间轴 | `/timeline` | 按年月归档 |
| 照片墙 | `/photos` | 瀑布流 + 点击大图 |
| 音乐盒 | `/music` | 播放列表 + 全站悬浮播放条 |
| 留言板 | `/message` | 访客留言 + 管理员楼中楼回复 |
| 友链 | `/friends` | 友情链接卡片 |

### 后台（9 个页面）

| 页面 | 路径 | 说明 |
|---|---|---|
| 登录 | `/admin/login` | BCrypt 校验 + Session（含防爆破、会话固定防护） |
| 仪表盘 | `/admin` | 文章/分类/评论/浏览统计 + 分类分布图 |
| 文章管理 | `/admin/blog` | 增删改查 + 推荐置顶 + 上下架 |
| 文章编辑 | `/admin/blog/edit` | 支持封面上传、标签、摘要、Markdown 式书写 |
| 分类管理 | `/admin/category` | 增删改查 + 图标 |
| 评论管理 | `/admin/comment` | 审核、回复、删除 |
| 留言管理 | `/admin/message` | 回复、删除 |
| 友链管理 | `/admin/friend` | 增删改查 |
| 照片墙管理 | `/admin/photo` | 上传图片 + 描述 |
| 音乐管理 | `/admin/music` | 曲目增删改 |
| 个人资料 | `/admin/profile` | 改昵称/头像/邮箱/简介/密码 |

---

## 四、目录结构

```
miguang-blog/
├── pom.xml
├── build.sh / run.sh              构建与启动脚本（绕开 Git Bash 的 mvn 路径问题）
├── sql/
│   └── miguang_mysql.sql          MySQL 建库脚本（含表结构 + 种子数据）
└── src/main/
    ├── java/com/miguang/blog/
    │   ├── MiguangBlogApplication.java   启动类
    │   ├── common/                        Result / PageResult / 常量 / 工具 / 自定义异常
    │   ├── config/                        站点配置 / 登录拦截器 / 全局异常 / Model 注入 / 数据初始化
    │   ├── entity/                        8 个实体
    │   ├── mapper/                        8 个 Mapper 接口
    │   ├── service/ + service/impl/       8 组服务
    │   ├── vo/                            ArchiveVo / TagVo
    │   └── controller/
    │       ├── front/                     前台页面 + 前台 AJAX 接口
    │       └── admin/                     后台管理 9 个控制器
    └── resources/
        ├── application.yml                主配置（含 h2 / mysql 双 profile）
        ├── db/schema.sql                  H2 建表 + 初始化
        ├── db/schema-mysql.sql            MySQL 建表（5.7 / 8 通用）
        ├── seed/seed.json                 演示数据（12 篇博客 + 评论 + 留言 + 友链 + 照片 + 音乐）
        ├── mapper/*.xml                   8 个 MyBatis 映射文件
        ├── templates/                     前台 12 个 + 后台 11 个模板
        └── static/
            ├── css/  js/                  样式与交互
            ├── img/                       封面 / 壁纸 / 头像 / 照片墙 / 友链图标
            ├── music/                     3 首演示曲目
            └── lib/live2d/                Live2D 看板娘（组件 + Pio/Tia 双模型，全本地）
```

---

## 五、数据库配置

### 当前默认：MySQL

`application.yml` 顶层已经把 profile 设成 `mysql`：

```yaml
spring:
  profiles:
    active: mysql
```

对应的连接信息（本机实测可用）：

```yaml
spring:
  profiles: mysql
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://127.0.0.1:3306/miguang_blog?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: root
    password: root
    schema: classpath:db/schema-mysql.sql
```

换机器或改密码时只动这一段即可。

### 切换到 H2（免数据库）

想让项目在没有 MySQL 的环境里直接跑，把 `active` 改成 `h2`：

```yaml
spring:
  profiles:
    active: h2
```

数据落在 `./data/miguangdb.mv.db`，删掉这个文件就是全新库。

### 关于 MySQL 5.7 的一个坑

`db/schema.sql`（H2 用的那份）里面有 `CREATE INDEX IF NOT EXISTS`，
**MySQL 5.7 不支持这个语法**（那是 MariaDB 的扩展），照搬过去会在启动时直接报语法错误。
所以 MySQL 单独走 `db/schema-mysql.sql`：索引内联写在 `CREATE TABLE` 里，5.7 和 8.0 都能执行。

---

## 六、数据库表设计

| 表名 | 说明 | 关键字段 |
|---|---|---|
| `t_user` | 管理员 | username、password(BCrypt，旧 MD5 自动迁移)、nickname、avatar、email、intro、role |
| `t_blog` | 博客 | title、summary、content、cover、category_id、tags、views、like_count、recommend、published |
| `t_category` | 分类 | name、icon、sort_order |
| `t_comment` | 评论 | blog_id、parent_id（父评论，楼中楼）、nickname、email、avatar、content、is_admin |
| `t_message` | 留言 | parent_id、nickname、avatar、content、is_admin |
| `t_friend_link` | 友链 | name、url、logo、description、sort_order |
| `t_photo` | 照片墙 | title、url、description、place、shoot_time、sort_order |
| `t_music` | 音乐 | title、artist、cover、url、sort_order |

说明：留言表**不含邮箱字段**（留言板不需要回访通知，少一个字段少一份隐私负担）；
楼中楼统一用 `parent_id` 自关联，`0` 表示顶层，排序时按顶层分组再挂回复。

博客的 `tags` 字段用逗号分隔存字符串，读取时拆成 `tagArray`；标签云通过 SQL 聚合统计。

### 用户输入长度校验

评论和留言是对外开放的入口，必须在落库前拦住超长输入，否则数据库会直接抛 SQL 异常、
前端只看到一个 500。上限与字段宽度严格对齐：

| 字段 | 上限 | 对应字段 |
|---|---|---|
| 昵称 | 50 字 | `t_comment.nickname` / `t_message.nickname` |
| 邮箱 | 100 字 | `t_comment.email` |
| 评论 / 留言内容 | 1000 字 | `t_comment.content` / `t_message.content` |

超限时返回可读提示（如「昵称最多 50 个字，当前 60 个」）。常量集中在 `Constants` 里，
改字段宽度时记得同步改。

> 注意：长度校验放在 HTML 转义**之前**。转义会把 `<` 变成 `&lt;`，转义后再比对长度就不准了。

---

## 七、踩过的坑（重要）

### 1. `SERVER__PORT` 环境变量会劫持端口
Spring 的宽松绑定会把环境变量 `SERVER__PORT` 识别为 `server.port`，导致应用不听 8080。
启动时显式指定命令行参数即可覆盖：`--server.port=8080`

### 2. Thymeleaf 里「字面量拼接 + 括号内比较」会炸
这种写法 **会报 `Cannot execute GREATER THAN`**：

```html
<!-- ❌ 错误 -->
th:style="'font-size:' + (11 + (t.count > 4 ? 4 : t.count)) + 'px;'"
```

正确写法是把整个表达式放进 `${}`，或用字面量替换语法 `|...|`：

```html
<!-- ✅ 正确 -->
th:with="fs=${11 + (t.count > 4 ? 4 : t.count)}"
th:style="|font-size:${fs}px;|"
```

原因是 Thymeleaf 在字符串拼接上下文里会把括号内容当字面量解析，运算符无法执行。
**凡是 `${}` 里带比较/三元嵌套的地方，一律用 `|...|` 包裹。**

### 3. Git Bash 下 `mvn` 脚本路径转换失败
`mvn` 的 shell 脚本在 Git Bash 里会因为路径转换问题找不到 `plexus-classworlds`。
本项目的 `build.sh` / `run.sh` 直接调用 Java 主类绕开该问题：

```bash
java -classpath "$MAVEN_HOME/boot/plexus-classworlds-2.7.0.jar" \
     -Dclassworlds.conf="$MAVEN_HOME/bin/m2.conf" \
     -Dmaven.home="$MAVEN_HOME" \
     org.codehaus.plexus.classworlds.launcher.Launcher clean package
```

### 4. 关掉 URL 上的 `;jsessionid`
默认 Tomcat 在客户端不带 Cookie 时会把 sessionId 重写到 URL 里。加一行配置禁用：

```yaml
server:
  servlet:
    session:
      tracking-modes: cookie
```

### 5. curl 访问本机要走 `--noproxy`
系统代理开启时 curl 会把 `127.0.0.1` 的请求也转发给代理，加上 `--noproxy '*'` 即可。

### 6. Live2D 组件与模型全本地化
`live2d-widgets@1.0.1` 的 `dist/` 与 `fghrsh/live2d_api` 的模型（Pio、Tia）已全部下载到
`static/lib/live2d/`，并把配置里的 CDN 地址改成相对路径，**无网也能跑**。

### 7. MySQL 5.7 不支持 `CREATE INDEX IF NOT EXISTS`
H2 那份建表脚本（`db/schema.sql`）里用了 `CREATE INDEX IF NOT EXISTS`，
这是 **MariaDB 的扩展语法，MySQL 5.7 直接报语法错误**（8.0 也不支持）。
所以切 MySQL 时必须换 `db/schema-mysql.sql`，把索引内联写进 `CREATE TABLE`。
本机 MySQL 是 5.7.26，就是踩在这上面才发现两份脚本不能共用。

### 8. 构建期间不要改项目里的脚本文件
Maven 构建时 `build.sh` 是分块读取执行的，构建途中编辑它会读到错位的内容并报语法错
（明明 `bash -n` 检查是通过的）。要改脚本请等构建结束。

---

## 八、素材来源

| 素材 | 来源 | 许可 |
|---|---|---|
| 封面图 / 壁纸 / 照片墙 | Unsplash | 免费商用 |
| 头像 | Unsplash | 免费商用 |
| 友链图标 | 本项目生成的 SVG | 自有 |
| 音乐（3 首演示曲） | SoundHelix | 免费演示 |
| Live2D 看板娘 | live2d-widgets + fghrsh/live2d_api | 开源 |

> 演示素材仅用于展示，正式上线请替换为自己的内容。

---

## 九、常见问题

**Q：端口被占用？**
```bash
java -jar target/miguang-blog.jar --server.port=9090
```

**Q：想清空演示数据重新开始？**

MySQL（当前默认）—— 重建库，重启后会重新灌演示数据：

```bash
mysql -uroot -p -e "DROP DATABASE miguang_blog;"
mysql -uroot -p < sql/miguang_mysql.sql
```

H2 —— 删掉 `data/` 目录即可，重启后会重新初始化。

**Q：启动报 `Unknown database 'miguang_blog'`？**
数据库要先手动建一次（Spring 只能建表，不能建库）：
```bash
mysql -uroot -p < sql/miguang_mysql.sql
```

**Q：改了模板不生效？**
开发期 `thymeleaf.cache: false` 已关闭缓存，直接刷新页面即可。

**Q：上传的图片在哪？**
默认落在项目根目录 `upload/`，由 `miguang.upload-path` 配置。

## 七、生产部署

### 环境变量（不改任何配置文件即可部署）

| 变量 | 说明 | 缺省 |
|------|------|------|
| `DB_USER` / `DB_PASS` | 数据库账号密码 | root / root |
| `COOKIE_SECURE` | HTTPS 部署设 `true`，会话 Cookie 只走加密通道 | false |
| `TZ` | 时区 | 系统默认 |

### Docker 一键部署

```bash
# 1. 本机构建 jar（或 CI 构建）
bash build.sh

# 2. 打镜像并运行（upload/logs 挂载到宿主机，容器重建数据不丢）
docker build -t miguang-blog .
docker run -d --name miguang-blog \
  -p 8080:8080 \
  -e DB_USER=blog -e DB_PASS=你的密码 \
  -e COOKIE_SECURE=true \
  -v /srv/miguang/upload:/app/upload \
  -v /srv/miguang/logs:/app/logs \
  miguang-blog
```

镜像基于 `eclipse-temurin:8-jre`，已装 Noto CJK 中文字体——文章 OG 分享卡（无封面时自动生成的 1200x630 标题图）依赖中文字体渲染，缺字体环境会输出方块。

### 裸机（systemd 示例）

```ini
[Unit]
Description=miguang-blog
After=network.target mysql.service

[Service]
WorkingDirectory=/srv/miguang
ExecStart=/usr/bin/java -Xms128m -Xmx512m -XX:MaxMetaspaceSize=192m -jar miguang-blog.jar --server.port=8080
Environment=DB_USER=blog
Environment=DB_PASS=你的密码
Environment=COOKIE_SECURE=true
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

Linux 服务器同样需要中文字体（`apt install fonts-noto-cjk` 或 `yum install google-noto-sans-cjk-ttc-fonts`），否则 OG 分享卡中文变方块。

### 部署前检查清单

- [ ] 执行 `sql/miguang_mysql.sql` 建库建表（只需一次）
- [ ] 改掉默认管理员密码（admin/123456）
- [ ] 配置 `miguang.site-url`（社交分享卡片 / canonical / robots.txt 需要绝对地址）
- [ ] HTTPS 反代后面设置 `COOKIE_SECURE=true`
- [ ] 确认服务器有中文字体（OG 卡渲染）
