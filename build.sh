#!/usr/bin/env bash
# ============================================================
#  觅光博客 · 构建 / 运行辅助脚本
#
#  为什么需要它？
#  本机 Git Bash 直接执行 maven 自带的 bin/mvn 会报
#  "找不到或无法加载主类 org.codehaus.plexus.classworlds.launcher.Launcher"
#  —— 是那个 shell 脚本在 MSYS 下的路径转换问题。
#  这里改成直接用 java 拉起 classworlds launcher，稳定可靠。
#
#  用法：
#    ./build.sh              # 编译打包
#    ./build.sh clean        # 清理后重新打包
#    ./build.sh run          # 打包并前台启动
#    ./build.sh start        # 后台启动（日志写 logs/app.log）
#    ./build.sh stop         # 停掉后台进程
# ============================================================
set -euo pipefail

APP_HOME="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$APP_HOME"

# ---------- 环境 ----------
export JAVA_HOME="C:/Program Files/Java/jdk1.8.0_152"
JAVA_BIN="$JAVA_HOME/bin/java"
MAVEN_HOME="D:/Maven/apache-maven-3.9.3-bin/apache-maven-3.9.3"
MAVEN_BOOT="$MAVEN_HOME/boot/plexus-classworlds-2.7.0.jar"

if [ ! -x "$JAVA_BIN.exe" ] && [ ! -x "$JAVA_BIN" ]; then
    echo "!! 找不到 JDK：$JAVA_HOME"
    echo "   请修改本脚本顶部的 JAVA_HOME"
    exit 1
fi

MVN_VERSION=$("$JAVA_BIN" -version 2>&1 | head -1)
echo ">> 使用 $MVN_VERSION"

# ---------- 调用 Maven ----------
mvn_run() {
    "$JAVA_BIN" \
        -classpath "$MAVEN_BOOT" \
        "-Dclassworlds.conf=$MAVEN_HOME/bin/m2.conf" \
        "-Dmaven.home=$MAVEN_HOME" \
        "-Dmaven.multiModuleProjectDirectory=$APP_HOME" \
        "-Dfile.encoding=UTF-8" \
        org.codehaus.plexus.classworlds.launcher.Launcher "$@"
}

JAR="$APP_HOME/target/miguang-blog.jar"
PID_FILE="$APP_HOME/.app.pid"

# 端口：环境变量 SERVER__PORT 会被 Spring 宽松绑定当成 server.port，
# 命令行参数优先级最高，显式指定压回去。
PORT="${MIGUANG_PORT:-8080}"
APP_ARGS=("-Dfile.encoding=UTF-8" "-jar" "$JAR" "--server.port=$PORT" "--server.address=127.0.0.1")

case "${1:-package}" in
    clean)
        mvn_run clean package -DskipTests
        echo ">> 构建完成：$JAR"
        ;;
    package|"")
        mvn_run package -DskipTests
        echo ">> 构建完成：$JAR"
        ;;
    run)
        mvn_run package -DskipTests
        echo ">> 启动中（端口 $PORT），按 Ctrl+C 停止"
        exec "$JAVA_BIN" "${APP_ARGS[@]}"
        ;;
    start)
        mvn_run package -DskipTests
        mkdir -p "$APP_HOME/logs"
        nohup "$JAVA_BIN" "${APP_ARGS[@]}" > "$APP_HOME/logs/app.log" 2>&1 &
        echo $! > "$PID_FILE"
        echo ">> 已在后台启动，PID=$(cat "$PID_FILE")，端口 $PORT"
        echo ">> 日志：$APP_HOME/logs/app.log"
        ;;
    stop)
        if [ -f "$PID_FILE" ]; then
            MSYS_NO_PATHCONV=1 taskkill /F /PID "$(cat "$PID_FILE")" >/dev/null 2>&1 \
                || kill "$(cat "$PID_FILE")" 2>/dev/null || true
            rm -f "$PID_FILE"
            echo ">> 已停止"
        else
            echo ">> 没有找到运行中的进程（PID 文件不存在）"
        fi
        ;;
    *)
        echo "未知参数：$1"
        echo "可用：clean | package | run | start | stop"
        exit 1
        ;;
esac
