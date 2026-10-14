from pathlib import Path
import json, hashlib, datetime, zipfile, xml.etree.ElementTree as ET, posixpath, csv
from pypdf import PdfReader
ROOT=Path(__file__).resolve().parents[1]
SRC=Path(r'D:\云服务工程项目\老师下发的参考资料和作业')
OUT=ROOT/'source'; OUT.mkdir(exist_ok=True)
names=[('S1','1 云计算平台和环境的搭建、配置、与部署机制20260924 (1).pdf'),('S2','学号_姓名_班级一Cloud Service Enginee (1).doc'),('S3','C0云服务工程概述（Overview）20260910.pdf'),('S4','C1+2SOA设计基础和云计算开发环境与平台20261001.pptx'),('S5','C1云服务工程概述与基础20260917 (1).pdf')]
ns={'a':'http://schemas.openxmlformats.org/drawingml/2006/main','p':'http://schemas.openxmlformats.org/presentationml/2006/main','r':'http://schemas.openxmlformats.org/officeDocument/2006/relationships'}
manifest=[];coverage=[]
for sid,name in names:
 p=SRC/name; d=OUT/sid;d.mkdir(exist_ok=True)
 item={'id':sid,'name':name,'path':str(p),'format':p.suffix,'bytes':p.stat().st_size,'mtime':datetime.datetime.fromtimestamp(p.stat().st_mtime,datetime.timezone(datetime.timedelta(hours=8))).isoformat(),'sha256':hashlib.sha256(p.read_bytes()).hexdigest()}
 pages=[]
 if p.suffix=='.pdf':
  reader=PdfReader(p)
  item['pages']=len(reader.pages)
  for i,page in enumerate(reader.pages,1):
   txt=page.extract_text(extraction_mode='layout')
   (d/f'page-{i:03}.txt').write_text(txt,encoding='utf-8')
   pages.append({'page':i,'text':txt,'characters':len(txt)})
 elif p.suffix=='.pptx':
  with zipfile.ZipFile(p) as z:
   rels={r.attrib['Id']:r.attrib['Target'] for r in ET.fromstring(z.read('ppt/_rels/presentation.xml.rels'))}
   pres=ET.fromstring(z.read('ppt/presentation.xml'))
   for i,s in enumerate(pres.find('p:sldIdLst',ns),1):
    target=posixpath.normpath('ppt/'+rels[s.attrib['{'+ns['r']+'}id']]); x=ET.fromstring(z.read(target))
    txt='\n'.join(t.text or '' for t in x.findall('.//a:t',ns))
    relpath=posixpath.dirname(target)+'/_rels/'+posixpath.basename(target)+'.rels'
    relationships=[]; notes=[]
    if relpath in z.namelist():
     for rel in ET.fromstring(z.read(relpath)):
      relationships.append(dict(rel.attrib))
      if rel.attrib['Type'].endswith('/notesSlide'):
       nt=posixpath.normpath(posixpath.dirname(target)+'/'+rel.attrib['Target'])
       nx=ET.fromstring(z.read(nt)); notes=[t.text or '' for t in nx.findall('.//a:t',ns)]
    obj={'page':i,'part':target,'hidden':x.attrib.get('show')=='0','text':txt,'notes':notes,'relationships':relationships,'characters':len(txt)}
    pages.append(obj);(d/f'page-{i:03}.txt').write_text(txt+'\n[NOTES]\n'+'\n'.join(notes),encoding='utf-8')
   item['slides']=len(pages);item['hidden_slides']=[x['page'] for x in pages if x['hidden']]
   item['embedded_objects']=[n for n in z.namelist() if n.startswith('ppt/embeddings/')]
   item['smartart_parts']=[n for n in z.namelist() if n.startswith('ppt/diagrams/')]
   item['external_relationships']=[]
   for n in z.namelist():
    if n.endswith('.rels'):
     for r in ET.fromstring(z.read(n)):
      if r.attrib.get('TargetMode')=='External':item['external_relationships'].append({'part':n,**r.attrib})
 else:item['reading']='Pending read-only Word COM extraction and PDF conversion'
 if pages:
  (d/'pages.json').write_text(json.dumps(pages,ensure_ascii=False,indent=2),encoding='utf-8')
  (d/'all-text.txt').write_text('\n\n'.join(f'===== {sid} PAGE {r["page"]} =====\n'+r['text']+('\nNOTES:\n'+'\n'.join(r['notes']) if 'notes' in r else '') for r in pages),encoding='utf-8')
  for r in pages:coverage.append({'source':sid,'page':r['page'],'text_extracted':True,'method':'pypdf layout' if p.suffix=='.pdf' else 'OOXML native order including notes and hidden','text_read':False,'image_viewed':False,'ocr':'pending','requirements':'pending','questions':'pending'})
 manifest.append(item)
(OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
(OUT/'coverage-extraction.json').write_text(json.dumps(coverage,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps([{k:v for k,v in x.items() if k not in ['external_relationships','smartart_parts']} for x in manifest],ensure_ascii=False,indent=2))
