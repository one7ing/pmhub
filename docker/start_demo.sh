#!/bin/bash
# 演示用：在已运行的 gateway/monitor 之外，再拉起 4 个业务服务
cd /c/pmhub || exit 1
LOG_DIR="/c/pmhub/logs/boot"
mkdir -p "$LOG_DIR"

run() {
  local name=$1 port=$2 path=$3
  if [ ! -f "$path" ]; then echo "[跳过] $name 无 jar"; return; fi
  java -Xmx512m -Dfile.encoding=UTF-8 -Dserver.port=$port -jar "$path" > "$LOG_DIR/$name.out" 2>&1 &
  echo "[启动] $name :$port pid=$!"
}

run pmhub-system   6801 pmhub-modules/pmhub-system/target/pmhub-system.jar
sleep 10
run pmhub-auth     6800 pmhub-auth/target/pmhub-auth.jar
run pmhub-project  6806 pmhub-modules/pmhub-project/target/pmhub-project.jar
run pmhub-workflow 6808 pmhub-modules/pmhub-workflow/target/pmhub-workflow.jar

echo "[等待] 4 个服务已提交"
wait
