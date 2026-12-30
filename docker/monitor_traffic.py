# -*- coding: utf-8 -*-
"""
给 Grafana 制造真实业务流量。
分四段：正常登录 -> 错误登录 -> 业务混流浏览 -> 完整三级审批 -> 限流压测。
所有的请求都走网关，和浏览器访问是同一条链路，指标才有意义。
"""
import json
import threading
import time
import urllib.error
import urllib.request
from collections import Counter

BASE = "http://127.0.0.1:6880"
COLLEGE_ID = 300
stats = Counter()


def call(path, method="GET", body=None, token=None, timeout=15):
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read().decode("utf-8") or "{}")
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode("utf-8") or "{}")
        except Exception:
            return e.code, {}
    except Exception as e:
        return 0, {"err": str(e)}


def login(user, pwd="123456"):
    code, body = call("/auth/login", "POST", {"username": user, "password": pwd})
    return code, body.get("token")


def phase_login():
    users = ["student1", "counselor1", "college1", "school1", "admin"]
    tokens = {}
    for _ in range(3):
        for u in users:
            code, tk = login(u)
            stats["登录成功" if code == 200 else "登录异常"] += 1
            if tk:
                tokens[u] = tk
    print("  正常登录 %d 次" % (len(users) * 3))
    return tokens


def phase_login_fail():
    for i in range(8):
        code, _ = login("laige", "wrong-pass-%d" % i)
        stats["错误登录"] += 1
    print("  错误登录 8 次（用体验账号 laige，避免锁掉学生账号）")


def phase_browse(tokens):
    """混合读接口，模拟几个人同时在用系统"""
    rounds = 24
    for i in range(rounds):
        tk_student = tokens["student1"]
        tk_admin = tokens["admin"]
        call("/workflow/apply/page?pageNum=1&pageSize=10", token=tk_student)
        call("/workflow/apply/dashboard", token=tk_student)
        call("/workflow/apply/todo", token=tk_admin)
        call("/project/ledger/page?pageNum=1&pageSize=10", token=tk_student)
        call("/project/ledger/stats", token=tk_student)
        call("/project/review/my?pageNum=1&pageSize=10", token=tk_admin)
        call("/project/review/stats", token=tk_admin)
        call("/workflow/notify/my?pageNum=1&pageSize=10", token=tk_student)
        call("/system/user/list?pageNum=1&pageSize=10", token=tk_admin)
        time.sleep(2)
    print("  混流浏览 %d 轮" % rounds)


def create_and_approve(tokens, index):
    """一个完整业务闭环：学生建单 -> 三级审批 -> 自动立项"""
    name = "【监控验证】%s 校园数据看板" % ("甲乙丙丁"[index % 4])
    code, body = call("/workflow/apply/save", "POST", {
        "projectName": name,
        "category": "创新训练",
        "description": "用于验证监控链路与审批流的连通性",
        "collegeId": COLLEGE_ID,
        "collegeName": "计算机学院",
        "advisorId": 302,
        "advisorName": "李辅导员",
        "budget": 8000,
        "beginTime": "2026-11-01",
        "endTime": "2027-05-01",
    }, token=tokens["student1"])
    if code != 200 or not body.get("data"):
        print("  [跳过] 建单失败: %s %s" % (code, body.get("msg")))
        return None
    apply_id = body["data"]

    code, body = call("/workflow/apply/%s/submit" % apply_id, "POST", {
        "counselorId": 302, "collegeLeaderId": 303, "schoolLeaderId": 304,
    }, token=tokens["student1"])
    stats["提交申报" if code == 200 else "提交失败"] += 1
    if code != 200:
        print("  [跳过] 提交失败: %s %s" % (code, body.get("msg")))
        return apply_id

    for user in ("counselor1", "college1", "school1"):
        code, body = call("/workflow/apply/%s/approve" % apply_id, "POST",
                          {"comment": "同意，符合申报要求"}, token=tokens[user])
        stats["审批通过" if code == 200 else "审批失败"] += 1
        if code != 200:
            print("  [跳过] %s 审批失败: %s %s" % (user, code, body.get("msg")))
            break
        time.sleep(1)
    return apply_id


def phase_rate_limit(tokens):
    """打满令牌桶，制造 429，让‘限流拒绝’这条曲线有数据"""
    total, concurrency = 260, 40
    counter = {"i": 0}
    lock = threading.Lock()
    codes = Counter()

    def worker():
        while True:
            with lock:
                if counter["i"] >= total:
                    return
                counter["i"] += 1
            code, _ = call("/project/ledger/page?pageNum=1&pageSize=5",
                           token=tokens["student1"], timeout=8)
            with lock:
                codes[code] += 1

    ts = [threading.Thread(target=worker) for _ in range(concurrency)]
    [t.start() for t in ts]
    [t.join() for t in ts]
    print("  限流压测 %d 次请求，返回分布 %s" % (total, dict(codes)))


def main():
    t0 = time.time()
    print("[1/5] 正常登录")
    tokens = phase_login()
    print("[2/5] 错误登录")
    phase_login_fail()
    print("[3/5] 业务混流浏览（约 50 秒）")
    phase_browse(tokens)
    print("[4/5] 完整审批链路")
    for i in range(1):
        aid = create_and_approve(tokens, i)
        print("  apply=%s" % aid)
        time.sleep(2)
    print("[5/5] 限流压测")
    phase_rate_limit(tokens)
    print("耗时 %.1fs  统计 %s" % (time.time() - t0, dict(stats)))


if __name__ == "__main__":
    main()
