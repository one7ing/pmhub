# -*- coding: utf-8 -*-
"""逐条执行 Grafana 面板里的 PromQL，确认每个面板都有数据，而不是画出一块白板。"""
import json
import urllib.parse
import urllib.request

PROM = "http://127.0.0.1:9090/api/v1/query"
DASH = r"C:\pmhub\docker\grafana\dashboards\pmhub-overview.json"


def query(expr, timeout=20):
    data = urllib.parse.urlencode({"query": expr}).encode()
    req = urllib.request.Request(PROM, data=data, method="POST")
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8"))


def normalize(expr):
    # 模板变量在 Prometheus 里没有值，放开成"全部"
    return (expr.replace("$job", ".*")
                .replace("${job}", ".*")
                .replace("$__rate_interval", "5m")
                .replace("$__interval", "1m"))


def main():
    dash = json.load(open(DASH, encoding="utf-8"))
    ok, empty, bad = [], [], []
    for panel in dash["panels"]:
        if panel.get("type") == "row":
            print("\n=== %s ===" % panel.get("title"))
            continue
        for target in panel.get("targets", []):
            expr = target.get("expr", "").strip()
            if not expr:
                continue
            try:
                res = query(normalize(expr))
            except Exception as e:
                bad.append((panel["title"], expr, str(e)))
                print("  [异常] %-30s %s" % (panel["title"], e))
                continue
            series = res.get("data", {}).get("result", [])
            if not series:
                empty.append((panel["title"], expr))
                print("  [空]   %-30s %s" % (panel["title"], expr))
                continue
            vals = [float(s["value"][1]) for s in series if "value" in s]
            sample = ", ".join(
                "%s=%.3f" % (s["metric"].get("job") or s["metric"].get("uri")
                            or s["metric"].get("instance") or "-", float(s["value"][1]))
                for s in series[:3])
            print("  [有]   %-30s 序列 %2d 例: %s" % (panel["title"], len(series), sample))
            ok.append(panel["title"])
    print("\n结果：有数据 %d 条，空 %d 条，异常 %d 条" % (len(ok), len(empty), len(bad)))
    if empty:
        print("\n空的面板：")
        for t, e in empty:
            print("  -", t, "|", e)


if __name__ == "__main__":
    main()
