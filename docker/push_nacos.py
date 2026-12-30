# -*- coding: utf-8 -*-
"""从 pmhub_nacos.sql 解析 config_info 并推送到 Nacos"""
import re, sys, urllib.request, urllib.parse

SQL = r"C:\pmhub\sql\pmhub_nacos.sql"
NACOS = "http://127.0.0.1:8848/nacos"

def split_values(s):
    """解析 VALUES (...) 里的顶层参数"""
    args, buf, i, n = [], [], 0, len(s)
    in_str = False
    while i < n:
        c = s[i]
        if in_str:
            if c == "'":
                if i + 1 < n and s[i+1] == "'":
                    buf.append("'"); i += 2; continue
                in_str = False; i += 1; continue
            if c == "\\" and i + 1 < n:
                nx = s[i+1]
                buf.append({'n': '\n', 'r': '\r', 't': '\t', '0': '\0',
                            "'": "'", '"': '"', '\\': '\\'}.get(nx, nx))
                i += 2; continue
            buf.append(c); i += 1; continue
        if c == "'":
            in_str = True; i += 1; continue
        if c == ',':
            args.append("".join(buf).strip()); buf = []; i += 1; continue
        if c == ')':
            args.append("".join(buf).strip()); break
        buf.append(c); i += 1
    return args

raw = open(SQL, encoding="utf-8").read()
# 把整条 INSERT 拼成一行（去掉换行）
rows = []
for m in re.finditer(r"INSERT\s+INTO\s+`config_info`\s*\([^)]*\)\s*VALUES\s*\(", raw, re.I):
    start = m.end()
    # 找匹配的右括号（考虑字符串内）
    i, depth, in_str = start, 1, False
    while i < len(raw):
        c = raw[i]
        if in_str:
            if c == "\\": i += 2; continue
            if c == "'": in_str = False
        elif c == "'":
            in_str = True
        elif c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0: break
        i += 1
    rows.append(split_values(raw[start:i]))

print("解析到 %d 条配置" % len(rows))
ok = 0
for a in rows:
    if len(a) < 4:
        print("  跳过字段不足的一行:", len(a)); continue
    data_id = a[1].strip("'")
    group = a[2].strip("'")
    content = a[3]
    body = urllib.parse.urlencode({
        "dataId": data_id, "group": group, "content": content, "type": "yaml"
    }).encode()
    req = urllib.request.Request(NACOS + "/v1/cs/configs", data=body, method="POST")
    try:
        r = urllib.request.urlopen(req, timeout=15)
        print("  [%s] %s/%s  %d 字节 -> %s" % (r.status, group, data_id, len(content.encode()), r.read().decode()))
        ok += 1
    except Exception as e:
        print("  [ERR] %s/%s -> %s" % (group, data_id, e))
print("成功 %d / %d" % (ok, len(rows)))
