# -*- coding: utf-8 -*-
"""
统一修复 logback.xml 的日志过滤配置。

问题：原配置用 LevelFilter 精确匹配 INFO，且 onMismatch=DENY，
导致 WARN 级别日志既不进 info.log 也不进 error.log（error.log 只收 ERROR），
等于 WARN 级别的日志在文件里完全消失。告警、慢接口提示这类关键信息正好都是 WARN。

修法：和 gateway 保持一致，用 INFO(ACCEPT/NEUTRAL) + WARN(ACCEPT/DENY) 两级过滤，
效果是 info.log 收 INFO 和 WARN，error.log 仍只收 ERROR，不重复写。
"""
import re, sys, io

FILES = [
    r"C:\pmhub\pmhub-auth\src\main\resources\logback.xml",
    r"C:\pmhub\pmhub-modules\pmhub-gen\src\main\resources\logback.xml",
    r"C:\pmhub\pmhub-modules\pmhub-job\src\main\resources\logback.xml",
    r"C:\pmhub\pmhub-modules\pmhub-project\src\main\resources\logback.xml",
    r"C:\pmhub\pmhub-modules\pmhub-system\src\main\resources\logback.xml",
    r"C:\pmhub\pmhub-modules\pmhub-workflow\src\main\resources\logback.xml",
]

PATTERN = re.compile(
    r'<filter class="ch\.qos\.logback\.classic\.filter\.LevelFilter">\s*'
    r'<!--[^>]*-->\s*<level>INFO</level>\s*'
    r'<!--[^>]*-->\s*<onMatch>ACCEPT</onMatch>\s*'
    r'<!--[^>]*-->\s*<onMismatch>DENY</onMismatch>\s*</filter>',
    re.S,
)

REPLACEMENT = '''<!-- INFO / WARN 都收：原来只收 INFO，WARN 级别的告警和慢接口日志在文件里看不到 -->
        <filter class="ch.qos.logback.classic.filter.LevelFilter">
            <level>INFO</level>
            <onMatch>ACCEPT</onMatch>
            <onMismatch>NEUTRAL</onMismatch>
        </filter>
        <filter class="ch.qos.logback.classic.filter.LevelFilter">
            <level>WARN</level>
            <onMatch>ACCEPT</onMatch>
            <onMismatch>DENY</onMismatch>
        </filter>'''

dry = "--apply" not in sys.argv
total = 0
for f in FILES:
    try:
        c = io.open(f, encoding="utf-8").read()
    except Exception as e:
        print("skip %s: %s" % (f, e))
        continue
    n = len(PATTERN.findall(c))
    total += n
    name = f.split("\\")[-3]
    if n == 0:
        print("%-12s 无需修改（可能已修过）" % name)
        continue
    new = PATTERN.sub(REPLACEMENT, c)
    print("%-12s 命中 %d 处" % (name, n))
    if not dry:
        io.open(f, "w", encoding="utf-8").write(new)
print("合计 %d 处%s" % (total, "（试运行，未写入）" if dry else "，已写入"))
