import urllib.request, urllib.parse, time, json
def q(expr):
    u="http://127.0.0.1:9090/api/v1/query?"+urllib.parse.urlencode({"query":expr})
    d=json.load(urllib.request.urlopen(u,timeout=10))
    r=d.get("data",{}).get("result",[])
    return r[0]["value"][1] if r else "empty"
print("healthy@t0 =", q('prometheus_http_requests_total{handler="/-/healthy"}'))
print("up==0计数  =", q('count(up == 0)'))
time.sleep(33)
print("healthy@t1 =", q('prometheus_http_requests_total{handler="/-/healthy"}'))
