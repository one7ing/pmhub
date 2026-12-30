import json
import re
import urllib.request
from pathlib import Path

ROOT = Path(r"C:\pmhub")
BASE = "http://localhost:6880"

login_body = json.dumps({"username": "admin", "password": "123456"}).encode()
req = urllib.request.Request(BASE + "/auth/login", data=login_body, method="POST", headers={"Content-Type": "application/json"})
with urllib.request.urlopen(req, timeout=10) as r:
    login = json.loads(r.read())
token = (login.get("data") or {}).get("token") or login.get("token")

calls = json.loads((ROOT / "docs" / "openapi-vs-frontend.json").read_text(encoding="utf-8"))["calls"]
unique = sorted({(c["path"], c["method"]) for c in calls})

subs = {
    "/system/user/{}": "/1",
    "/system/dept/{}": "/101",
    "/system/role/{}": "/2",
    "/system/menu/{}": "/100",
    "/system/dict/data/type/{}": "/sys_normal_disable",
    "/workflow/apply/file/download/{}": "/dummy",
    "/workflow/apply/file/list/{}": "/a-2026-0412",
    "/workflow/apply/{}/timeline": "/a-2026-0412/timeline",
    "/workflow/apply/{}": "/a-2026-0412",
    "/project/ledger/detail/{}": "/p-1001",
    "/project/review/form/{}": "/ra-p1001-admin",
    "/project/review/project/{}": "/p-1001",
    "/project/review/item/delete/{}": "/RI001",
    "/project/review/unassign/{}": "/ra-p1005-admin",
    "/workflow/apply/{}/approve": "/a-2026-0412/approve",
    "/workflow/apply/{}/reject": "/a-2026-0412/reject",
    "/workflow/apply/{}/retry-project": "/a-2026-0412/retry-project",
    "/workflow/apply/{}/submit": "/a-2026-0412/submit",
    "/workflow/apply/{}/withdraw": "/a-2026-0412/withdraw",
    "/workflow/notify/outbox/{}/resend": "/9001/resend",
    "/project/{}": "/p-1001",
}

results = []
for path, method in unique:
    real = path
    for k, v in subs.items():
        if real == k:
            real = v
            break
    req = urllib.request.Request(
        BASE + real,
        method="OPTIONS",
        headers={"Authorization": f"Bearer {token}"},
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            status = r.status
            allow = r.headers.get("Allow", "")
    except urllib.error.HTTPError as e:
        status = e.code
        allow = e.headers.get("Allow", "")
    except Exception as e:
        status = "ERR"
        allow = str(e)
    ok = status == 200 and method in {x.strip() for x in allow.split(",")}
    results.append({"path": path, "method": method, "status": status, "allow": allow, "ok": ok})
    if not ok:
        print("FAIL", method, path, "status=", status, "allow=", allow)

print("CHECKED", len(results), "OK", sum(1 for x in results if x["ok"]), "FAIL", sum(1 for x in results if not x["ok"]))
(ROOT / "docs" / "api-options-check.json").write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")
