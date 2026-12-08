import json,urllib.request,urllib.parse,gzip,re
K="AIzaSyDGVWNynQE5zTLqO9MzWN6cVf71drurZ_o"; P="egypt-trains-4f89b"
r=urllib.request.Request(f"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={K}",data=b'{"returnSecureToken":true}',headers={"Content-Type":"application/json"})
tok=json.load(urllib.request.urlopen(r,timeout=20))["idToken"]
def sv(f,k):
    o=f.get(k) or {}
    return o.get("stringValue","")
def iv(f,k):
    o=f.get(k) or {}
    return int(o.get("integerValue","0") or 0)
n=0; tokp=None; total=0
out=gzip.open('/home/sandbox/app/assets/pairs.jsonl.gz','wt',encoding='utf-8')
while True:
    q={"pageSize":"300"}
    if tokp: q["pageToken"]=tokp
    url=f"https://firestore.googleapis.com/v1/projects/{P}/databases/(default)/documents/pairs?"+urllib.parse.urlencode(q)
    req=urllib.request.Request(url,headers={"Authorization":"Bearer "+tok})
    j=json.load(urllib.request.urlopen(req,timeout=120))
    docs=j.get("documents",[])
    for d in docs:
        fl=d.get("fields") or {}
        tr=[]
        for v in ((fl.get("tr") or {}).get("arrayValue",{}).get("values") or []):
            m=((v.get("mapValue") or {}).get("fields") or {})
            cl={k:iv(m["cl"]["mapValue"]["fields"],k) for k in ((m.get("cl") or {}).get("mapValue",{}).get("fields") or {})}
            st=[x.get("stringValue","") for x in ((m.get("st") or {}).get("arrayValue",{}).get("values") or [])]
            tr.append({"n":sv(m,"n"),"d":sv(m,"d"),"a":sv(m,"a"),"o":iv(m,"o"),"dur":iv(m,"dur"),"km":iv(m,"km"),"ty":sv(m,"ty"),"cl":cl,"st":st})
        out.write(json.dumps({"f":sv(fl,"f"),"t":sv(fl,"t"),"tr":tr},ensure_ascii=False,separators=(",",":"))+"\n")
        total+=1
    n+=1; tokp=j.get("nextPageToken")
    if not tokp: break
out.close()
print("pages",n,"pairs",total)
