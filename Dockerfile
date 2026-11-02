# ============================================================
#  觅光博客 · 生产部署镜像
#
#  构建：  docker build -t miguang-blog .
#  运行：  docker run -d --name miguang-blog \
#            -p 8080:8080 \
#            -e DB_USER=blog -e DB_PASS=你的数据库密码 \
#            -e TZ=Asia/Shanghai \
#            -v /srv/miguang/upload:/app/upload \
#            -v /srv/miguang/logs:/app/logs \
#            miguang-blog
#
#  HTTPS 反代（Nginx/Caddy）后面记得加：
#            -e COOKIE_SECURE=true
#  数据库： 默认连 host.docker.internal:3306/miguang_blog，跨机器部署用
#            --add-host 或改 application.yml 的 datasource url
# ============================================================

FROM eclipse-temurin:8-jre

# 中文字体：OG 分享卡用 Graphics2D 画中文标题，无字体环境会渲染成方块
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig fonts-noto-cjk \
    && rm -rf /var/lib/apt/lists/*

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx512m -XX:MaxMetaspaceSize=192m"

WORKDIR /app

# 只拷构建产物，依赖层缓存在 pom 变更之外
COPY target/miguang-blog.jar app.jar

# upload（图片/音频）与 logs 走卷挂载，容器重建数据不丢
VOLUME ["/app/upload", "/app/logs"]

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar --server.port=8080"]
