raise SystemExit('Disabled after user excluded actual experimental reports and native PowerDesigner models from this audit. Do not execute.')
from pathlib import Path
import hashlib,json,zipfile,xml.etree.ElementTree as ET,collections,csv
OUT=Path(__file__).parent
W=Path('D:/云服务工程项目'); P=W/'FootballCloud'; S=Path('C:/Users/19148/Desktop/云服务器')
def sha(p):
 h=hashlib.sha256()
 with p.open('rb') as f:
  for b in iter(lambda:f.read(1024*1024),b''):h.update(b)
 return h.hexdigest()
def save(name,x): (OUT/name).write_text(json.dumps(x,ensure_ascii=False,indent=2),encoding='utf-8')
ns={'w':'http://schemas.openxmlformats.org/wordprocessingml/2006/main','a':'attribute','c':'collection','o':'object'}
docs=[]
for d in [S/'检查_20261007_文字信息复核'/'report.docx']:
 z=zipfile.ZipFile(d); blocks=[]; images=[]
 for n in z.namelist():
  if n.startswith('word/') and n.endswith('.xml'):
   r=ET.fromstring(z.read(n))
   for i,b in enumerate(r.findall('.//w:p',ns),1):
    t=''.join(b.itertext()) if False else ''.join(x.text or '' for x in b.findall('.//w:t',ns))
    if t:blocks.append({'part':n,'paragraph':i,'text':t})
  if n.startswith('word/media/'):
   b=z.read(n); dest=OUT/'report-media'/Path(n).name; dest.parent.mkdir(exist_ok=True);dest.write_bytes(b)
   images.append({'entry':n,'path':str(dest),'sha256':hashlib.sha256(b).hexdigest(),'bytes':len(b)})
 docs.append({'path':str(d),'sha256':sha(d),'modified':d.stat().st_mtime,'blocks':blocks,'images':images})
 (OUT/'actual-report-text.txt').write_text('\n'.join(f"{b['part']} p{b['paragraph']}: {b['text']}" for b in blocks),encoding='utf-8')
save('actual-report-extraction.json',docs)
models=[]
for base in [S/'实验一成果',S/'实验一报告工作成果'/'可编辑模型和导出图']:
 for p in base.glob('*.eam'):
  r=ET.parse(p).getroot(); names=[]; objs=[]
  for e in r.iter():
   if e.tag.startswith('{object}') and e.attrib.get('Id'):
    data={x.tag.split('}')[-1]:x.text for x in list(e) if x.tag.startswith('{attribute}') and x.tag.split('}')[-1] in ['Name','Code','Comment','ObjectID']}
    objs.append({'type':e.tag.split('}')[-1],'id':e.attrib['Id'],**data})
  model={'path':str(p),'sha256':sha(p),'xml_parsed':True,'object_counts':dict(collections.Counter(o['type'] for o in objs)),'objects':objs}
  models.append(model)
save('models-inspection.json',models)
zip_path=W/'交付包'/'FootballCloud_完整项目与说明_20260929.zip'; z=zipfile.ZipFile(zip_path)
entries=z.namelist(); (OUT/'delivery-zip-entries.txt').write_text('\n'.join(entries),encoding='utf-8')
comparisons=[]
for rel in ['football-portal/src/main/webapp/index.html','football-portal/src/main/webapp/assets/app.js','football-portal/src/main/webapp/assets/media.js','football-services/src/main/java/cloud/football/service/FootballFacade.java','docs/TECHNICAL_ARCHITECTURE.md','pom.xml']:
 matches=[n for n in entries if n.replace('\\','/').endswith('/FootballCloud/'+rel) or n==rel]
 for n in matches:
  now=P/rel; b=z.read(n); comparisons.append({'relative':rel,'entry':n,'zip_sha256':hashlib.sha256(b).hexdigest(),'current_exists':now.exists(),'current_sha256':sha(now) if now.exists() else None,'equal':now.exists() and hashlib.sha256(b).hexdigest()==sha(now)})
save('delivery-zip-inspection.json',{'path':str(zip_path),'sha256':sha(zip_path),'entry_count':len(entries),'matching_artifacts':[n for n in entries if n.lower().endswith(('.doc','.docx','.eam','.pdm','.cdm','.project','.classpath'))],'comparisons':comparisons})
deploy=[]
for build,live in [(P/'football-portal/target/football-portal.war',P/'.runtime/tomcat/webapps/football-portal.war'),(P/'football-paas/target/football-paas.ear',P/'.runtime/wildfly/deployments/football-paas.ear')]:
 deploy.append({'build':str(build),'live':str(live),'build_exists':build.exists(),'live_exists':live.exists(),'build_sha256':sha(build) if build.exists() else None,'live_sha256':sha(live) if live.exists() else None,'equal':build.exists() and live.exists() and sha(build)==sha(live)})
save('deployment-hashes.json',deploy)
print('DOC blocks',len(docs[0]['blocks']),'images',len(docs[0]['images']),'models',len(models),'ZIP entries',len(entries));print(json.dumps(comparisons,ensure_ascii=False,indent=2));print(json.dumps(deploy,ensure_ascii=False,indent=2))
