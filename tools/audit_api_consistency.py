import json
import re
from pathlib import Path

ROOT = Path(r"C:\pmhub")
BACKEND = [ROOT / "pmhub-modules", ROOT / "pmhub-auth"]
FRONTEND_API = ROOT / "pmhub-web" / "src"


def strip_comments(s):
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    s = re.sub(r"//[^\n]*", "", s)
    return s


def annotation_paths(args):
    if not args:
        return []
    paths = []
    for m in re.finditer(r'(?:value|path)\s*=\s*(\{[^}]*\}|"[^"]+")', args):
        paths += re.findall(r'"([^"]+)"', m.group(1))
    if not paths:
        paths = re.findall(r'"([^"]+)"', args)
    return paths


def annotation_method(args):
    m = re.search(r'method\s*=\s*(?:RequestMethod\.)?([A-Z]+)', args or "")
    if m:
        return m.group(1)
    return None


def join_path(base, sub):
    if not base:
        base = ""
    if not sub:
        sub = ""
    p = "/" + "/".join(x.strip("/") for x in (base, sub) if x.strip("/"))
    return p if p != "/" else "/"


backend = []
for root in BACKEND:
    for f in root.rglob("*Controller.java"):
        raw = f.read_text(encoding="utf-8", errors="ignore")
        src = strip_comments(raw)
        class_m = re.search(r"@RequestMapping\s*(\((?:[^()]|\([^()]*\))*\))?\s*(?:@[A-Za-z0-9_.]+(?:\([^)]*\))?\s*)*public\s+class\s+(\w+)", src)
        class_base = ""
        class_name = f.stem
        if class_m:
            class_base = (annotation_paths(class_m.group(1)) or [""])[0]
            class_name = class_m.group(2)
        method_re = re.compile(
            r"@(GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|RequestMapping)\s*"
            r"(\((?:[^()]|\([^()]*\))*\))?\s*"
            r"(?:@[A-Za-z0-9_.]+(?:\([^)]*\))?\s*)*"
            r"(?:public|protected|private)\s+[^\n{;]+\s+(\w+)\s*\(",
            re.S,
        )
        for m in method_re.finditer(src):
            kind, args, method_name = m.group(1), m.group(2), m.group(3)
            paths = annotation_paths(args) or [""]
            if kind == "RequestMapping":
                verb = annotation_method(args)
            else:
                verb = kind.replace("Mapping", "").upper()
            for p in paths:
                backend.append({
                    "path": join_path(class_base, p),
                    "method": verb or "ANY",
                    "controller": class_name,
                    "file": str(f.relative_to(ROOT)),
                    "handler": method_name,
                })

backend.sort(key=lambda x: (x["path"], x["method"]))

# frontend calls
fe_calls = []
for f in list((FRONTEND_API / "api").rglob("*.js")) + list((FRONTEND_API).rglob("*.jsx")):
    txt = f.read_text(encoding="utf-8", errors="ignore")
    for m in re.finditer(r"http\.(get|post|put|del|delete|upload)\s*\(\s*(`[^`]*`|'[^']*'|\"[^\"]*\")", txt):
        verb, rawurl = m.group(1), m.group(2)[1:-1]
        # remove base query in literal; template expressions become {}
        url = re.sub(r"\$\{[^}]+\}", "{}", rawurl)
        # 路径拼接：'/file/list/' + applyId 视为 /file/list/{}
        if url.endswith("/") and re.match(r"\s*\+", txt[m.end():]):
            url += "{}"
        url = url.split("?")[0]
        if verb == "upload":
            verb = "POST"
        fe_calls.append({
            "method": "DELETE" if verb in ("del", "delete") else verb.upper(),
            "path": url,
            "file": str(f.relative_to(ROOT)),
        })

# direct fetch outside http.js
direct_fetch = []
for f in list(FRONTEND_API.rglob("*.js")) + list(FRONTEND_API.rglob("*.jsx")):
    if f.name == "http.js":
        continue
    txt = f.read_text(encoding="utf-8", errors="ignore")
    for m in re.finditer(r"fetch\s*\(\s*(`[^`]*`|'[^']*'|\"[^\"]*\")", txt):
        url = re.sub(r"\$\{[^}]+\}", "{}", m.group(1)[1:-1])
        direct_fetch.append({"path": url, "file": str(f.relative_to(ROOT))})


def norm(p):
    p = p.split("?")[0]
    p = re.sub(r"\{[^}]+\}", "{}", p)
    p = re.sub(r"/+$", "", p)
    return p or "/"


def backend_keys(b):
    p = norm(b["path"])
    paths = [p]
    # 网关对 auth 服务会去掉 /auth 前缀，登录/登出属于这种情况
    if p == "/login":
        paths.append("/auth/login")
    if p == "/logout":
        paths.append("/auth/logout")
    return [(x, b["method"]) for x in paths]


backend_key_set = {k for b in backend for k in backend_keys(b)}
fe_keys = {(norm(c["path"]), c["method"]) for c in fe_calls}


def compatible(fk, bk):
    fp, fm = fk
    bp, bm = bk
    return fp == bp and (bm == "ANY" or bm == fm)


unmatched_fe = sorted([k for k in fe_keys if not any(compatible(k, b) for b in backend_key_set)])
unmatched_be = sorted([k for k in backend_key_set if not any(compatible(f, k) for f in fe_keys)])

print("BACKEND_ENDPOINTS", len(backend))
print("FRONTEND_CALLS", len(fe_calls), "UNIQUE", len(fe_keys))
print("UNMATCHED_FRONTEND", len(unmatched_fe))
for p, m in unmatched_fe:
    calls = [c for c in fe_calls if norm(c["path"]) == p and c["method"] == m]
    print("  FE", m, p, "->", calls[0]["file"])
    # 是否路径存在但方法不一致
    alt = [b for b in backend if norm(b["path"]) == p]
    if alt:
        print("     路径存在，后端方法:", sorted({a["method"] for a in alt}))
print("UNMATCHED_BACKEND", len(unmatched_be))
for p, m in unmatched_be:
    rows = [b for b in backend if any(norm(x["path"]) == p for x in [b])]
    if rows:
        print("  BE", m, p, "->", rows[0]["controller"], rows[0]["handler"])
print("DIRECT_FETCH", len(direct_fetch))
for d in direct_fetch:
    print("  FETCH", d["path"], d["file"])

out = ROOT / "docs" / "api-consistency-scan.json"
out.write_text(json.dumps({"backend": backend, "frontend": fe_calls, "unmatched_fe": unmatched_fe, "unmatched_be": unmatched_be, "direct_fetch": direct_fetch}, ensure_ascii=False, indent=2), encoding="utf-8")
print("WROTE", out)
