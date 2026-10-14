from pathlib import Path
import urllib.request,urllib.error,json,datetime,hashlib,time
root=Path(__file__).resolve().parents[1];out=root/'evidence/http';out.mkdir(exist_ok=True)
base='http://127.0.0.1:8088/football-portal/api/v1'
targets=[('tomcat-root','http://127.0.0.1:8088/'),('wildfly-root','http://127.0.0.1:8080/'),('portal','http://127.0.0.1:8088/football-portal/'),('health',base+'/health'),('navigation',base+'/navigation'),('me-anonymous',base+'/me'),('admin-anonymous',base+'/admin/users'),('release',base+'/releases/active'),('competitions',base+'/competitions'),('players',base+'/players?limit=3'),('teams',base+'/teams?limit=3'),('matches',base+'/matches?limit=3'),('snapshots',base+'/game/snapshots'),('scenarios-anonymous',base+'/scenarios')]
results=[]
def get(name,url):
 start=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat()
 try:
  try:res=urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'FootballCloud-course-audit-readonly'}),timeout=35)
  except urllib.error.HTTPError as e:res=e
  body=res.read();headers={k:v for k,v in res.headers.items() if k.lower() not in ['set-cookie','authorization']};status=res.status
  suffix='.json' if 'json' in headers.get('Content-Type','') else '.html';file=out/(name+suffix);file.write_bytes(body)
  row={'name':name,'time':start,'method':'GET','url':url,'status':status,'headers':headers,'bytes':len(body),'sha256':hashlib.sha256(body).hexdigest(),'body_file':str(file.relative_to(root))};results.append(row)
  return json.loads(body) if suffix=='.json' else None
 except Exception as e:results.append({'name':name,'time':start,'method':'GET','url':url,'error':repr(e)});return None
for name,url in targets:get(name,url)
(out/'results.json').write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps([{k:v for k,v in r.items() if k not in ['headers','sha256','body_file']} for r in results],ensure_ascii=False,indent=2))
