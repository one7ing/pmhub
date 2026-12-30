import urllib.request, urllib.parse
N="http://127.0.0.1:8848/nacos"
def get(d,g="DEFAULT_GROUP"):
    u=N+"/v1/cs/configs?"+urllib.parse.urlencode({"dataId":d,"group":g})
    return urllib.request.urlopen(u,timeout=10).read().decode("utf-8")
c=get("pmhub-monitor-dev.yml")
c=c.replace("prometheus-url: http://localhost:9090","prometheus-url: http://127.0.0.1:9090")
c=c.replace("# 容器内访问宿主机的 Prometheus；若 monitor 直接跑在本机可改 localhost",
            "# 用 127.0.0.1 而不是 localhost：Windows 上 localhost 会先走 IPv6(::1)，\n    # 而 Prometheus 容器只监听 IPv4，会表现为「端口通但 Java 连不上」")
b=urllib.parse.urlencode({"dataId":"pmhub-monitor-dev.yml","group":"DEFAULT_GROUP","content":c,"type":"yaml"}).encode()
print(urllib.request.urlopen(urllib.request.Request(N+"/v1/cs/configs",data=b,method="POST"),timeout=10).read().decode())
print([l for l in c.split("\n") if "prometheus-url" in l])
