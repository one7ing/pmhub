-- 登录日志客户端字段兜底回填（幂等）
-- 历史记录未采集浏览器/系统，无法还原真实值，统一标记为“未知”；
-- 登录地点按 IP 判断：内网地址标记“内网IP”，其余无法判断的标记“未知”。
-- 仅处理空值记录，重复执行不会覆盖已经采集到的真实数据。

UPDATE sys_logininfor
SET browser = CASE
                  WHEN browser IS NULL OR browser = '' THEN '未知'
                  ELSE browser
              END,
    os = CASE
             WHEN os IS NULL OR os = '' THEN '未知'
             ELSE os
         END,
    login_location = CASE
                         WHEN login_location IS NOT NULL AND login_location <> '' THEN login_location
                         WHEN ipaddr LIKE '127.%'
                             OR ipaddr LIKE '10.%'
                             OR ipaddr LIKE '192.168.%'
                             OR (ipaddr LIKE '172.%'
                                 AND CAST(SUBSTRING_INDEX(SUBSTRING_INDEX(ipaddr, '.', 2), '.', -1) AS UNSIGNED) BETWEEN 16 AND 31)
                             THEN '内网IP'
                         ELSE '未知'
                     END
WHERE browser IS NULL
   OR browser = ''
   OR os IS NULL
   OR os = ''
   OR login_location IS NULL
   OR login_location = '';