import json
import sys
from pathlib import Path

ROOT = Path(r"C:\pmhub")
tags = sys.argv[1:] or ["sys-config-controller"]
doc = {}
for f in ["api-openapi-system.json", "api-openapi-project.json", "api-openapi-workflow.json"]:
    doc.update(json.loads((ROOT / "docs" / f).read_text(encoding="utf-8")).get("paths", {}))
schemas = {}
for f in ["api-openapi-system.json", "api-openapi-project.json", "api-openapi-workflow.json"]:
    schemas.update(json.loads((ROOT / "docs" / f).read_text(encoding="utf-8")).get("components", {}).get("schemas", {}))
for p, ops in doc.items():
    for verb, op in ops.items():
        if verb.lower() not in ("get", "post", "put", "delete", "patch"):
            continue
        if (op.get("tags") or [""])[0] not in tags:
            continue
        print(f"\n### {verb.upper()} {p} — {op.get('summary','')}")
        for prm in op.get("parameters", []) or []:
            print("  param", prm.get("name"), prm.get("in"), "required=" + str(prm.get("required")), (prm.get("schema") or {}).get("type", ""))
        rb = op.get("requestBody")
        if rb:
            for ct, content in (rb.get("content") or {}).items():
                ref = (content.get("schema") or {}).get("$ref")
                print("  body", ct, ref or content.get("schema"))
        for code, resp in (op.get("responses") or {}).items():
            content = (resp.get("content") or {}).get("*/*") or (resp.get("content") or {}).get("application/json")
            if content:
                ref = (content.get("schema") or {}).get("$ref")
                if ref:
                    print("  resp", code, ref)
                    name = ref.split("/")[-1]
                    sch = schemas.get(name, {})
                    if sch.get("properties"):
                        print("    fields:", ", ".join(sch["properties"].keys()))
                    for k, v in (sch.get("properties") or {}).items():
                        if v.get("$ref") and "data" in k.lower():
                            dn = v["$ref"].split("/")[-1]
                            print("    data fields:", ", ".join((schemas.get(dn, {}).get("properties") or {}).keys()))
