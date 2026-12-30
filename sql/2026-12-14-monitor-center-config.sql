-- =====================================================================
-- 2026-12-14 监控中心配套配置（Nacos config_info）
--
-- 变更三处，全部靠字符串替换完成，重复执行无副作用（条件里做了「不含则跳过」保护）：
--   1) application-dev.yml：actuator 暴露清单去掉 prometheus、补 scheduledtasks
--      （监控服务现在直连 Actuator 读指标与定时任务，不再走 Prometheus 抓取）
--   2) pmhub-gateway-dev.yml：新增 /monitor/** 路由，StripPrefix=0
--      （网关不转发 /monitor 时前端监控页会 404）
--   3) pmhub-monitor-dev.yml：清掉 SBA 面板与 alert/Prometheus 告警配置，
--      换成 pmhub.monitor.* 聚合参数
--
-- md5 必须与 content 一致，否则 Nacos 侧可能判定内容未变化而不推送，
-- 所以统一用 MD5(新内容) 重新计算。
--
-- 执行库：pmhub-nacos（Nacos 配置库）
-- 注意：本脚本只改数据库配置内容，不重启、不部署任何服务；
--       执行后各服务需在 Nacos 控制台确认配置已生效（RefreshScope 支持热更新）。
-- =====================================================================

USE `pmhub-nacos`;

-- ---------------------------------------------------------------- 1) 共享配置
SET @app := (SELECT `content` FROM `config_info`
              WHERE `data_id` = 'application-dev.yml' AND `group_id` = 'DEFAULT_GROUP' AND `tenant_id` = '' LIMIT 1);

SET @app_new := REPLACE(@app,
    'include: ''health,info,metrics,prometheus,loggers,logfile,env,threaddump''',
    'include: ''health,info,metrics,loggers,logfile,env,threaddump,scheduledtasks''');

UPDATE `config_info`
SET `content` = @app_new,
    `md5` = MD5(@app_new),
    `gmt_modified` = NOW()
WHERE `data_id` = 'application-dev.yml' AND `group_id` = 'DEFAULT_GROUP' AND `tenant_id` = ''
  AND @app LIKE '%prometheus%';

-- ---------------------------------------------------------------- 2) 网关路由
SET @gw := (SELECT `content` FROM `config_info`
             WHERE `data_id` = 'pmhub-gateway-dev.yml' AND `group_id` = 'DEFAULT_GROUP' AND `tenant_id` = '' LIMIT 1);

SET @gw_new := REPLACE(@gw,
    '        # 流程模块
        - id: pmhub-workflow',
    '        # 监控服务
        - id: pmhub-monitor
          uri: lb://pmhub-monitor
          predicates:
            - Path=/monitor/**
          filters:
            - StripPrefix=0
        # 流程模块
        - id: pmhub-workflow');

UPDATE `config_info`
SET `content` = @gw_new,
    `md5` = MD5(@gw_new),
    `gmt_modified` = NOW()
WHERE `data_id` = 'pmhub-gateway-dev.yml' AND `group_id` = 'DEFAULT_GROUP' AND `tenant_id` = ''
  AND @gw NOT LIKE '%uri: lb://pmhub-monitor%';

-- ---------------------------------------------------------------- 3) 监控服务自身
SET @mon_new := '# 监控聚合参数（对应 MonitorProperties，支持 Nacos 热更新）
pmhub:
  monitor:
    # 代理 Actuator 的连接 / 读取超时（毫秒）
    connect-timeout-ms: 1000
    read-timeout-ms: 2000
    # 业务总览结果本地缓存秒数；详情 / 线程栈 / 实时日志不缓存
    overview-cache-seconds: 15
    # 一次总览并行扇出的整体兜底超时（毫秒）
    aggregate-timeout-ms: 3000
    # 积压警告阈值：最老停留超过 1 天记为「关注」
    warn-age-seconds: 86400
    # 积压异常阈值：最老停留超过 3 天记为「异常」
    error-age-seconds: 259200
    # 可被监控的服务白名单；instanceKey 必须命中此清单
    service-whitelist:
      - pmhub-gateway
      - pmhub-auth
      - pmhub-system
      - pmhub-project
      - pmhub-workflow
      - pmhub-monitor
';

-- 只要还残留 SBA / alert 配置就整体替换为新内容；已是新配置则不动
UPDATE `config_info`
SET `content` = @mon_new,
    `md5` = MD5(@mon_new),
    `gmt_modified` = NOW()
WHERE `data_id` = 'pmhub-monitor-dev.yml'
  AND `group_id` = 'DEFAULT_GROUP'
  AND `tenant_id` = ''
  AND (`content` LIKE '%alert:%' OR `content` LIKE '%boot:%admin%' OR `content` LIKE '%prometheus-url%');

-- 校验
-- SELECT `data_id`, `md5` = MD5(`content`) AS md5_ok FROM `config_info`
--  WHERE `data_id` IN ('application-dev.yml', 'pmhub-gateway-dev.yml', 'pmhub-monitor-dev.yml');
-- SELECT `content` LIKE '%pmhub-monitor%' FROM `config_info` WHERE `data_id` = 'pmhub-gateway-dev.yml';
