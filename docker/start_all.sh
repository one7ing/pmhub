#!/bin/bash
# PmHub 本地全量启动脚本（仅用于演示监控面板）
# 用法: bash docker/start_all.sh
cd /c/pmhub || exit 1

JAVA_OPTS="-Xmx512m -Dfile.encoding=UTF-8"
LOG_DIR="/c/pmhub/logs/boot"
mkdir -p "$LOG_DIR"

start() {
  local name=$1
  local path=$2
  if [ ! -f "$path" ]; then
    echo "[跳过] $name 缺少 jar: $path"
    return
  fi
  java $JAVA_OPTS -jar "$path" > "$LOG_DIR/$name.out" 2>&1 &
  echo "[启动] $name  pid=$!  日志=$LOG_DIR/$name.out"
}

start pmhub-system   pmhub-modules/pmhub-system/target/pmhub-system.jar
sleep 8
start pmhub-auth     pmhub-auth/target/pmhub-auth.jar
start pmhub-project  pmhub-modules/pmhub-project/target/pmhub-project.jar
start pmhub-workflow pmhub-modules/pmhub-workflow/target/pmhub-workflow.jar
sleep 8
start pmhub-gateway  pmhub-gateway/target/pmhub-gateway.jar
start pmhub-monitor  pmhub-monitor/target/pmhub-monitor.jar

echo "[等待] 所有服务已拉起，Ctrl+C 或 kill 本 shell 结束"
wait
