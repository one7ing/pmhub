#!/bin/bash
# PmHub 本地联调启动脚本（单服务模式，每个服务单独跑一个前台进程）
# 用法: ./start-local.sh gateway|system|project|workflow|auth
#
# 踩过的坑都固化在这里：
#   1. SERVER__PORT 环境变量会被 Spring 松散绑定成 server.port（宿主机上 = 60244），
#      表现为"配置里写 6808，实际监听一个莫名其妙的端口"，必须 unset
#   2. JVM 默认编码是 GBK，Nacos 客户端把配置串转字节时会用 GBK 编码，
#      再按 UTF-8 解析 → MalformedInputException，YAML 整份丢光。
#      表现为 "Could not resolve placeholder 'spring.datasource.druid.initialSize'"。
#      必须指定 -Dfile.encoding=UTF-8
#   3. 端口统一用 -Dserver.port 显式传，不信配置文件

JAVA="/c/Program Files/Java/jdk-17/bin/java.exe"
unset SERVER__PORT

case "$1" in
  gateway)
    # 网关必须单独限制直接内存：Netty 的 direct buffer 默认上限跟 -Xmx 一样是 512MB，
    # 意味着进程实际可能吃 1GB（堆 512 + 直接内存 512）。大请求体一旦把直接内存打满，
    # 池化 chunk 在异常路径上不归还，网关会进入"大响应全挂、小请求正常"的半瘫状态，
    # 只能重启恢复。显式压到 256MB，配合 RequestSizeLimitFilter 的 2MB 报文上限，
    # 正常流量足够，出问题时也死得更早、更容易定位。
    exec "$JAVA" -Xms256m -Xmx512m -XX:MaxDirectMemorySize=256m \
      -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 \
      -Dserver.port=6880 -jar /c/pmhub/pmhub-gateway/target/pmhub-gateway.jar
    ;;
  system)
    exec "$JAVA" -Xms256m -Xmx512m -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 \
      -Dserver.port=6801 -jar /c/pmhub/pmhub-modules/pmhub-system/target/pmhub-system.jar
    ;;
  project)
    exec "$JAVA" -Xms256m -Xmx512m -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 \
      -Dserver.port=6806 -jar /c/pmhub/pmhub-modules/pmhub-project/target/pmhub-project.jar
    ;;
  workflow)
    exec "$JAVA" -Xms256m -Xmx512m -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 \
      -Dserver.port=6808 -jar /c/pmhub/pmhub-modules/pmhub-workflow/target/pmhub-workflow.jar
    ;;
  auth)
    exec "$JAVA" -Xms256m -Xmx512m -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 \
      -Dserver.port=6800 -jar /c/pmhub/pmhub-auth/target/pmhub-auth.jar
    ;;
  *)
    echo "用法: $0 gateway|system|project|workflow|auth"
    exit 1
    ;;
esac
