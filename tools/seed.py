import json,os,sys,time,urllib.request,urllib.parse,concurrent.futures,hashlib
K="AIzaSyDGVWNynQE5zTLqO9MzWN6cVf71drurZ_o"; P="egypt-trains-4f89b"
BASE=f"https://firestore.googleapis.com/v1/projects/{P}/databases/(default)/documents"
API="https://obs.enr.gov.eg/api/v1/tickets/search"
CLS={"1210000":"AC 1","1210001":"AC 2","1210002":"Norm 1","1210003":"Norm 2","1210004":"Norm 3","1210005":"Reno 2","1210006":"Reno 3","1210007":"Dev 3","1210008":"Suburb","1210058":"G.A.L","1210059":"GA 2","1210060":"Improved","1210061":"AC 3","1210062":"Norm 3 Tahia"}
def token():
    req=urllib.request.Request(f"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={K}",data=b'{"returnSecureToken":true}',headers={"Content-Type":"application/json"})
    return json.load(urllib.request.urlopen(req,timeout=20))["idToken"]
def fetch_pair(a,b,date="2026-12-09"):
    q=urllib.parse.urlencode({"from":a,"to":b,"transfers":"false","with_reservations":"true","without_reservations":"true","skip_places_information":"true","departureDate":date,"project":"enr"})
    req=urllib.request.Request(API+"?"+q,headers={"User-Agent":"Mozilla/5.0","Accept":"application/json"})
    with urllib.request.urlopen(req,timeout=40) as r:
        return json.load(r)
def to_doc(trips):
    out=[]
    for t in trips:
        try:
            s=t["steps"][0]; frm=s["fromDate"]; fin=s["finishDate"]
            ty=""
            for f in s["train"].get("fields",[]):
                if f.get("key")=="enr_train_description": ty=f.get("name") or ""
            cl={CLS.get(k,k):v for k,v in (t.get("classesCostMap") or {}).items()}
            out.append({"n":s["train"]["name"],"d":frm[11:16],"a":fin[11:16],"o":1 if fin[:10]>frm[:10] else 0,
                        "dur":int(t.get("duration") or 0),"km":int(t.get("distance") or 0),"ty":ty,"cl":cl,
                        "st":[r["id"] for r in s.get("route",[])]})
        except Exception: continue
    return out
def commit(writes,tok):
    req=urllib.request.Request(BASE+":commit?key="+K,data=json.dumps({"writes":writes}).encode(),headers={"Content-Type":"application/json","Authorization":"Bearer "+tok})
    return json.load(urllib.request.urlopen(req,timeout=60))
def pair_doc(a,b,trains):
    h=hashlib.sha1(json.dumps(trains,sort_keys=True,ensure_ascii=False).encode()).hexdigest()[:16]
    vals=[]
    for x in trains:
        vals.append({"mapValue":{"fields":{
            "n":{"stringValue":x["n"]},"d":{"stringValue":x["d"]},"a":{"stringValue":x["a"]},"o":{"integerValue":str(x["o"])},
            "dur":{"integerValue":str(x["dur"])},"km":{"integerValue":str(x["km"])},"ty":{"stringValue":x["ty"]},
            "cl":{"mapValue":{"fields":{k:{"integerValue":str(int(v))} for k,v in x["cl"].items()}}},
            "st":{"arrayValue":{"values":[{"stringValue":s} for s in x["st"]]}}}}})
    fields={"f":{"stringValue":a},"t":{"stringValue":b},"h":{"stringValue":h},"v":{"integerValue":"1"},"src":{"stringValue":"enr-api"},
            "tr":{"arrayValue":{"values":vals}}}
    return {"update":{"name":f"projects/{P}/databases/(default)/documents/pairs/{a}_{b}","fields":fields},
            "updateTransforms":[{"fieldPath":"u","setToServerValue":"REQUEST_TIME"}]}
if __name__=="__main__":
    pairs=json.load(open('/tmp/seed/pairs.json'))
    budget=float(sys.argv[1]) if len(sys.argv)>1 else 90
    donefile=sys.argv[2] if len(sys.argv)>2 else '/tmp/seed/done.txt'
    shard=int(sys.argv[3]) if len(sys.argv)>3 else 0
    nsh=int(sys.argv[4]) if len(sys.argv)>4 else 1
    done=set()
    for f in ['/tmp/seed/done.txt']+[f'/tmp/seed/done{i}.txt' for i in range(8)]:
        if os.path.exists(f): done|=set(x.strip() for x in open(f) if x.strip())
    pairs=[p for i,p in enumerate(pairs) if i%nsh==shard]
    t0=time.time(); tok=token(); batch=[]; n_ok=0; n_empty=0; n_err=0
    todo=[p for p in pairs if f"{p[0]}_{p[1]}" not in done]
    print("todo",len(todo),"of",len(pairs),flush=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=80) as ex:
        futs={}; it=iter(todo)
        def submit_next():
            try: p=next(it)
            except StopIteration: return False
            futs[ex.submit(fetch_pair,p[0],p[1])]=p; return True
        for _ in range(24): submit_next()
        while futs and time.time()-t0<budget:
            donef,_=concurrent.futures.wait(list(futs),return_when=concurrent.futures.FIRST_COMPLETED,timeout=max(1,budget-(time.time()-t0)))
            for f in donef:
                p=futs.pop(f)
                try:
                    trains=to_doc(f.result())
                    if not trains:
                        with open('/tmp/seed/empties.txt','a') as fh: fh.write(f"{p[0]}_{p[1]}\n")
                    batch.append(pair_doc(p[0],p[1],trains))
                    if trains: n_ok+=1
                    else: n_empty+=1
                    with open(donefile,'a') as fh: fh.write(f"{p[0]}_{p[1]}\n")
                except Exception:
                    n_err+=1
                    with open('/tmp/seed/retry.txt','a') as fh: fh.write(f"{p[0]}_{p[1]}\n")
                submit_next()
            if len(batch)>=40:
                try:
                    commit(batch,tok); batch=[]
                    print("progress",n_ok,n_empty,n_err,round(time.time()-t0),flush=True)
                except Exception as e:
                    print("commit error",str(e)[:160],flush=True)
                    try: tok=token()
                    except Exception: pass
    if batch:
        try: commit(batch,tok)
        except Exception as e: print("final commit error",str(e)[:160],flush=True)
    print(json.dumps({"ok":n_ok,"empty":n_empty,"err":n_err,"secs":round(time.time()-t0)}),flush=True)
