import urllib.request, urllib.parse
N="http://127.0.0.1:8848/nacos"
def get(d,g="DEFAULT_GROUP"):
    u=N+"/v1/cs/configs?"+urllib.parse.urlencode({"dataId":d,"group":g})
    return urllib.request.urlopen(u,timeout=10).read().decode("utf-8")
c=get("pmhub-monitor-dev.yml")
assert "expr: sum(up == 0)" in c
c=c.replace("expr: sum(up == 0)","expr: count(up == 0)")
b=urllib.parse.urlencode({"dataId":"pmhub-monitor-dev.yml","group":"DEFAULT_GROUP","content":c,"type":"yaml"}).encode()
print(urllib.request.urlopen(urllib.request.Request(N+"/v1/cs/configs",data=b,method="POST"),timeout=10).read().decode())
print([l.strip() for l in c.split("\n") if "up == 0" in l])
