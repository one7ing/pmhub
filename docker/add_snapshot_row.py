# -*- coding: utf-8 -*-
"""
在看板顶部插入一排"当前值"数字卡片（Stat 面板）。

背景：原看板全是折线图，只能看趋势，读不出具体数字。
本脚本在最上方插入「速览」行 + 6 个 Stat 面板，原有面板整体下移 5 行，
相对布局不变。
"""
import json
from pathlib import Path

P = Path(__file__).parent / "grafana" / "dashboards" / "pmhub-overview.json"

DS = {"type": "prometheus", "uid": "prometheus"}

SNAPSHOTS = [
    # (id, title, expr, unit, decimals, thresholds[(color, value)], x)
    (
        201, "当前总 QPS",
        'sum(rate(http_server_requests_seconds_count{job=~"$job"}[$__rate_interval])) or vector(0)',
        "reqps", 2, [("green", None), ("yellow", 50), ("red", 200)], 0,
    ),
    (
        202, "当前 P99 耗时",
        'max(histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket{job=~"$job"}[$__rate_interval])))) or vector(0)',
        "s", 3, [("green", None), ("yellow", 0.5), ("red", 2)], 4,
    ),
    (
        203, "5xx 错误率",
        '(sum(rate(http_server_requests_seconds_count{job=~"$job", status=~"5.."}[$__rate_interval])) or vector(0)) '
        '/ clamp_min(sum(rate(http_server_requests_seconds_count{job=~"$job"}[$__rate_interval])), 0.0001)',
        "percentunit", 2, [("green", None), ("yellow", 0.01), ("red", 0.05)], 8,
    ),
    (
        204, "待办积压",
        'max(pmhub_approval_pending) or vector(0)',
        "short", 0, [("green", None), ("yellow", 10), ("red", 30)], 12,
    ),
    (
        205, "最老待办已等待",
        'max(pmhub_approval_oldest_seconds) / 3600 or vector(0)',
        "h", 1, [("green", None), ("yellow", 24), ("red", 72)], 16,
    ),
    (
        206, "连接池占用",
        'sum(druid_connections_active) / clamp_min(sum(druid_connections_max), 1)',
        "percentunit", 1, [("green", None), ("yellow", 0.7), ("red", 0.9)], 20,
    ),
]


def build_stat(pid, title, expr, unit, decimals, steps, x):
    return {
        "id": pid,
        "type": "stat",
        "title": title,
        "datasource": DS,
        "gridPos": {"h": 4, "w": 4, "x": x, "y": 1},
        "targets": [{
            "refId": "A",
            "expr": expr,
            "instant": True,
            "range": False,
            "legendFormat": title,
        }],
        "options": {
            "reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
            "orientation": "auto",
            "textMode": "value_and_name",
            "colorMode": "background",
            "graphMode": "area",
            "justifyMode": "auto",
            "wideLayout": True,
        },
        "fieldConfig": {
            "defaults": {
                "unit": unit,
                "decimals": decimals,
                "color": {"mode": "thresholds"},
                "thresholds": {
                    "mode": "absolute",
                    "steps": [
                        {"color": c, "value": v} for c, v in steps
                    ],
                },
            },
            "overrides": [],
        },
    }


def main():
    d = json.loads(P.read_text(encoding="utf-8"))
    panels = d["panels"]

    # 幂等：已插过就不重复插
    if any(p.get("id") == 200 for p in panels):
        print("已存在速览行，跳过")
        return

    # 原面板整体下移 5 行
    for p in panels:
        p["gridPos"]["y"] += 5

    new_row = {
        "id": 200,
        "type": "row",
        "title": "0. 关键指标速览（当前值，不是趋势）",
        "collapsed": False,
        "gridPos": {"h": 1, "w": 24, "x": 0, "y": 0},
        "panels": [],
    }

    stats = [build_stat(*s) for s in SNAPSHOTS]
    d["panels"] = [new_row] + stats + panels

    P.write_text(json.dumps(d, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"已插入 1 行 + {len(stats)} 个 Stat 面板，原有 {len(panels)} 个面板下移 5 行")


if __name__ == "__main__":
    main()
