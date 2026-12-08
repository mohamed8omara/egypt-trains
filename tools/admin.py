import json,sys,time,re,urllib.request
KEY=sys.argv[1]; P="egypt-trains-4f89b"
def b64(b): 
    import base64; return base64.urlsafe_b64encode(b).rstrip(b'=')
def oauth():
    import jwt as pyjwt
    sa=json.load(open(KEY))
    now=int(time.time())
    claims={"iss":sa["client_email"],"scope":"https://www.googleapis.com/auth/datastore","aud":"https://oauth2.googleapis.com/token","iat":now,"exp":now+3600}
    tok=pyjwt.encode(claims,sa["private_key"],algorithm="RS256")
    body=urllib.parse.urlencode({"grant_type":"urn:ietf:params:oauth:grant-type:jwt-bearer","assertion":tok}).encode()
    r=urllib.request.Request("https://oauth2.googleapis.com/token",data=body,headers={"Content-Type":"application/x-www-form-urlencoded"})
    return json.load(urllib.request.urlopen(r,timeout=30))["access_token"]
import urllib.parse
BASE=f"https://firestore.googleapis.com/v1/projects/{P}/databases/(default)/documents"
def commit(writes,tok):
    r=urllib.request.Request(BASE+":commit",data=json.dumps({"writes":writes}).encode(),headers={"Content-Type":"application/json","Authorization":"Bearer "+tok})
    return json.load(urllib.request.urlopen(r,timeout=90))
def sv(s): return {"stringValue":str(s)}
def iv(i): return {"integerValue":str(int(i))}
def bv(b): return {"booleanValue":bool(b)}
def main():
    tok=oauth()
    stations=json.load(open('/tmp/enr/stations.json',encoding='utf-8'))['stations']
    starter=set(re.findall(r'`(\d+)`',open('/tmp/enr/starter_governorates.md',encoding='utf-8').read()))
    writes=[]
    for s in stations:
        fields={"en":sv(s["en"]),"ar":sv(s["ar"]),"v":iv(1)}
        if s["id"] in starter: fields["st"]=bv(True)
        writes.append({"update":{"name":f"projects/{P}/databases/(default)/documents/stations/{s['id']}","fields":fields}})
    n=0
    for i in range(0,len(writes),400):
        commit(writes[i:i+400],tok); n+=len(writes[i:i+400])
    print("stations written",n)
    done=set()
    for f in ['/tmp/seed/done.txt']+[f'/tmp/seed/done{i}.txt' for i in range(8)]:
        try: done|=set(x.strip() for x in open(f) if x.strip())
        except Exception: pass
    meta={"v":iv(1),"stations":iv(len(stations)),"starter":iv(len(starter)),"pairsSeeded":iv(len(done)),
          "pairsTarget":iv(len(starter)*(len(starter)-1)),"source":sv("obs.enr.gov.eg api v1"),"api":sv("https://obs.enr.gov.eg/api/v1/tickets/search")}
    commit([{"update":{"name":f"projects/{P}/databases/(default)/documents/meta/dataset","fields":meta},
             "updateTransforms":[{"fieldPath":"u","setToServerValue":"REQUEST_TIME"}]}],tok)
    print("meta written")
    for doc in ["pairs/test_verify","stations/testx","meta/testx"]:
        try:
            r=urllib.request.Request(f"{BASE}/{doc}",headers={"Authorization":"Bearer "+tok},method="DELETE")
            urllib.request.urlopen(r,timeout=30); print("deleted",doc)
        except Exception as e: print("del fail",doc,str(e)[:60])
if __name__=="__main__": main()
