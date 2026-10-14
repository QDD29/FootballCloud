from pathlib import Path
import json,urllib.request,urllib.error,urllib.parse,datetime,hashlib
root=Path(__file__).resolve().parents[1]; project=root.parents[1]; out=root/'evidence/http'
base='http://127.0.0.1:8088/football-portal/api/v1'
player=json.loads((out/'players.json').read_text())['data'][0]['id']
match=json.loads((out/'matches.json').read_text())['data'][0]['id']
targets=[('player-detail','/players/'+urllib.parse.quote(player,safe='')),('match-detail','/matches/'+urllib.parse.quote(match,safe='')),('invalid-page','/players?pageSize=0'),('duplicate-query','/players?pageSize=3&pageSize=4'),('unknown-route','/audit-nonexistent-route'),('players-small','/players?pageSize=3')]
rows=[]
for name,path in targets:
    now=datetime.datetime.now().astimezone().isoformat()
    try:
        try: response=urllib.request.urlopen(base+path,timeout=30)
        except urllib.error.HTTPError as e: response=e
        raw=response.read(); (out/(name+'.json')).write_bytes(raw)
        rows.append(dict(name=name,time=now,method='GET',url=base+path,status=response.status,requestId=response.headers.get('X-Request-ID'),sha256=hashlib.sha256(raw).hexdigest(),body_file='evidence/http/'+name+'.json'))
    except Exception as e: rows.append(dict(name=name,time=now,error=repr(e)))
(out/'detail-results.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf8')
allrows=json.loads((out/'results.json').read_text())+rows
ids={r.get('requestId') or r.get('headers',{}).get('X-Request-ID') for r in allrows};ids.discard(None)
logrows=[]
for relative in ['.runtime/tomcat/logs/console.err','.runtime/wildfly/log/server.log']:
    for n,line in enumerate((project/relative).read_text(encoding='utf8',errors='replace').splitlines(),1):
        if any(i in line for i in ids):logrows.append(dict(file=str(project/relative),line=n,text=line))
(out/'request-id-log-chain.json').write_text(json.dumps(logrows,ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps(rows,ensure_ascii=False,indent=2));print('matched log lines',len(logrows))
