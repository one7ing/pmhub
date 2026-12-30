import json
import re
from pathlib import Path

ROOT = Path(r"C:\pmhub")
SRC = ROOT / "pmhub-web" / "src"


def norm(p):
    p = p.split("?")[0]
    p = re.sub(r"\{[^}]+\}", "{}", p)
    p = re.sub(r"/+$", "", p)
    return p or "/"


# live OpenAPI
live = []
for name in ["api-openapi-system.json", "api-openapi-project.json", "api-openapi-workflow.json"]:
    doc = json.loads((ROOT / "docs" / name).read_text(encoding="utf-8"))
    for p, methods in doc.get("paths", {}).items():
        for verb, op in methods.items():
            if verb.lower() in ("get", "post", "put", "delete", "patch"):
                live.append({
                    "path": norm(p),
                    "method": verb.upper(),
                    "tag": (op.get("tags") or [""])[0],
                    "summary": op.get("summary", ""),
                    "source": name,
                })

# auth 服务不在 springdoc 中，按网关实际路由补两条
live += [
    {"path": "/auth/login", "method": "POST", "tag": "auth", "summary": "登录", "source": "auth"},
    {"path": "/auth/logout", "method": "DELETE", "tag": "auth", "summary": "登出", "source": "auth"},
]

live_keys = {(x["path"], x["method"]) for x in live}

# frontend calls, including '/path/' + var
calls = []
for f in list((SRC / "api").rglob("*.js")) + list(SRC.rglob("*.jsx")):
    txt = f.read_text(encoding="utf-8", errors="ignore")
    for m in re.finditer(r"http\.(get|post|put|del|delete|upload)\s*\(\s*(`[^`]*`|'[^']*'|\"[^\"]*\")", txt):
        verb, raw = m.group(1), m.group(2)[1:-1]
        url = re.sub(r"\$\{[^}]+\}", "{}", raw)
        if url.endswith("/") and re.match(r"\s*\+", txt[m.end():]):
            url += "{}"
        url = url.split("?")[0]
        verb = "POST" if verb == "upload" else ("DELETE" if verb in ("del", "delete") else verb.upper())
        calls.append({"path": norm(url), "method": verb, "file": str(f.relative_to(ROOT))})

    # http.request({ url: '...', method: 'POST', ... }) 形式（下载/导出接口）
    lines = txt.splitlines()
    for i, line in enumerate(lines):
        if 'http.request(' not in line:
            continue
        block = "\n".join(lines[i:i + 8])
        um = re.search(r"url:\s*(`[^`]*`|'[^']*'|\"[^\"]*\")", block)
        mm = re.search(r"method:\s*'([A-Za-z]+)'", block)
        if not um or not mm:
            continue
        raw = um.group(1)[1:-1]
        url = re.sub(r"\$\{[^}]+\}", "{}", raw).split("?")[0]
        calls.append({"path": norm(url), "method": mm.group(1).upper(), "file": str(f.relative_to(ROOT))})

    # 统一 blobPost(...) 包装的导出接口
    for m in re.finditer(r"blobPost\(\s*(`[^`]*`|'[^']*'|\"[^\"]*\")", txt):
        raw = m.group(1)[1:-1]
        url = re.sub(r"\$\{[^}]+\}", "{}", raw).split("?")[0]
        calls.append({"path": norm(url), "method": "POST", "file": str(f.relative_to(ROOT))})

call_keys = {(c["path"], c["method"]) for c in calls}

missing = sorted([k for k in call_keys if k not in live_keys])
print("LIVE_ROUTES", len(live), "UNIQUE", len(live_keys))
print("FRONTEND_CALLS", len(calls), "UNIQUE", len(call_keys))
print("MISSING_IN_BACKEND", len(missing))
for p, m in missing:
    print("  ", m, p, "|", [c["file"] for c in calls if (c["path"], c["method"]) == (p, m)][0])
    alt = [x for x in live if x["path"] == p]
    if alt:
        print("     path exists with:", sorted({x["method"] for x in alt}))

# API functions that are defined but never imported/used by pages
api_files = list((SRC / "api").rglob("*.js"))
for f in api_files:
    txt = f.read_text(encoding="utf-8", errors="ignore")
    exported = re.findall(r"export const (\w+)\s*=", txt)
    page_text = "\n".join(p.read_text(encoding="utf-8", errors="ignore") for p in SRC.rglob("*.jsx"))
    unused = [name for name in exported if name not in page_text]
    if unused:
        print("UNUSED_API", f.name, ", ".join(unused))

json.dump({"live": live, "calls": calls, "missing": missing}, open(ROOT / "docs" / "openapi-vs-frontend.json", "w", encoding="utf-8"), ensure_ascii=False, indent=2)
print("WROTE docs/openapi-vs-frontend.json")
