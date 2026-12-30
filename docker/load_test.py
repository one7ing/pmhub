# -*- coding: utf-8 -*-
"""对网关 /project/** 并发打请求，制造瞬时压力以触发令牌桶限流"""
import threading, time, urllib.request, urllib.error
from collections import Counter

URL = "http://127.0.0.1:6880/project/list"
TOTAL = 240
CONCURRENCY = 40

codes = Counter()
lock = threading.Lock()
idx = 0
idx_lock = threading.Lock()


def worker():
    global idx
    while True:
        with idx_lock:
            if idx >= TOTAL:
                return
            idx += 1
        req = urllib.request.Request(URL, headers={"User-Agent": "pmhub-load"})
        try:
            with urllib.request.urlopen(req, timeout=5) as r:
                code = r.status
        except urllib.error.HTTPError as e:
            code = e.code
        except Exception as e:
            code = type(e).__name__
        with lock:
            codes[code] += 1


t0 = time.time()
ts = [threading.Thread(target=worker) for _ in range(CONCURRENCY)]
for t in ts:
    t.start()
for t in ts:
    t.join()
cost = time.time() - t0

print("总请求: %d  耗时: %.2fs  实际QPS: %.1f" % (TOTAL, cost, TOTAL / cost))
for k, v in sorted(codes.items(), key=lambda x: -x[1]):
    print("  HTTP %s : %d 次" % (k, v))
