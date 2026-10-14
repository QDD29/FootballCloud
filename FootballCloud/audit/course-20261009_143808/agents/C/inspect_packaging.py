from pathlib import Path
import zipfile,hashlib,json,io,struct,datetime
out=Path(__file__).parent;p=Path('D:/云服务工程项目/FootballCloud')
def sha(b):return hashlib.sha256(b).hexdigest()
war=p/'football-portal/target/football-portal.war';ear=p/'football-paas/target/football-paas.ear';res={'observed_at':datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat(),'archives':[],'assets':[]}
for path in [war,ear]:
 z=zipfile.ZipFile(path); rec={'path':str(path),'sha256':sha(path.read_bytes()),'mtime':path.stat().st_mtime,'entries':z.namelist(),'manifest':z.read('META-INF/MANIFEST.MF').decode(errors='replace') if 'META-INF/MANIFEST.MF' in z.namelist() else None,'classes':[]}
 for n in z.namelist():
  if n.endswith('.class'):
   b=z.read(n);rec['classes'].append({'entry':n,'major':struct.unpack('>H',b[6:8])[0]})
  if n.endswith('.jar'):
   j=zipfile.ZipFile(io.BytesIO(z.read(n)));cl=[a for a in j.namelist() if a.endswith('.class')]
   if cl:rec['classes'].append({'jar':n,'class_count':len(cl),'major_values':sorted({struct.unpack('>H',j.read(a)[6:8])[0] for a in cl}),'higher_than_java8':[{'entry':a,'major':struct.unpack('>H',j.read(a)[6:8])[0],'versioned_or_module_info':a.startswith('META-INF/versions/') or a=='module-info.class'} for a in cl if struct.unpack('>H',j.read(a)[6:8])[0]>52]})
 res['archives'].append(rec)
z=zipfile.ZipFile(war)
for rel in ['index.html','assets/app.js','assets/media.js','assets/styles.css']:
 src=p/'football-portal/src/main/webapp'/rel;exp=p/'.runtime/tomcat/webapps/football-portal'/rel
 res['assets'].append({'relative':rel,'source_sha256':sha(src.read_bytes()) if src.exists() else None,'war_sha256':sha(z.read(rel)) if rel in z.namelist() else None,'exploded_sha256':sha(exp.read_bytes()) if exp.exists() else None})
j=p/'.runtime/wildfly/deployments/mysql-connector-java-5.1.49.jar';z=zipfile.ZipFile(j);res['jdbc']={'path':str(j),'sha256':sha(j.read_bytes()),'manifest':z.read('META-INF/MANIFEST.MF').decode(errors='replace')}
(out/'packaging-inspection.json').write_text(json.dumps(res,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'archives':[{'path':a['path'],'manifest':a['manifest'],'classes':a['classes']} for a in res['archives']],'assets':res['assets'],'jdbc':res['jdbc']},ensure_ascii=False,indent=2))
