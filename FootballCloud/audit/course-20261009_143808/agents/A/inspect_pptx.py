import json, zipfile, posixpath, hashlib
from pathlib import Path
from xml.etree import ElementTree as E
base=Path(r'D:\云服务工程项目\老师下发的参考资料和作业')
out=Path(__file__).parent
f=next(base.glob('*.pptx'))
ns={'p':'http://schemas.openxmlformats.org/presentationml/2006/main','a':'http://schemas.openxmlformats.org/drawingml/2006/main','r':'http://schemas.openxmlformats.org/officeDocument/2006/relationships'}
def texts(root): return '\n'.join(''.join(p.itertext()) for p in root.findall('.//a:t',ns))
with zipfile.ZipFile(f) as z:
 def rels(p):
  rel=posixpath.join(posixpath.dirname(p),'_rels',posixpath.basename(p)+'.rels')
  return [dict(x.attrib) for x in E.fromstring(z.read(rel))] if rel in z.namelist() else []
 mapping={x['Id']:x['Target'] for x in rels('ppt/presentation.xml')}
 slides=[]
 for i,s in enumerate(E.fromstring(z.read('ppt/presentation.xml')).findall('p:sldIdLst/p:sldId',ns),1):
  path=posixpath.normpath(posixpath.join('ppt',mapping[s.attrib['{'+ns['r']+'}id']]))
  root=E.fromstring(z.read(path)); rr=rels(path)
  note=[x for x in rr if x['Type'].endswith('/notesSlide')]
  nt=''
  if note:
   np=posixpath.normpath(posixpath.join(posixpath.dirname(path),note[0]['Target']))
   nt=texts(E.fromstring(z.read(np)))
  slides.append({'sequence':i,'part':path,'hidden':root.attrib.get('show')=='0','text':texts(root),'notes':nt,'relationships':rr,'tables':len(root.findall('.//a:tbl',ns)),'groups':len(root.findall('.//p:grpSp',ns)),'graphic_frames':len(root.findall('.//p:graphicFrame',ns)),'pictures':len(root.findall('.//p:pic',ns))})
 external=[]
 for p in z.namelist():
  if p.endswith('.rels'):
   for r in E.fromstring(z.read(p)):
    if r.attrib.get('TargetMode')=='External': external.append({'part':p,**r.attrib})
 embeddings=[{'part':p,'size':len(z.read(p)),'sha256':hashlib.sha256(z.read(p)).hexdigest()} for p in z.namelist() if p.startswith('ppt/embeddings/')]
 report={'source':str(f),'slide_count':len(slides),'hidden_count':sum(s['hidden'] for s in slides),'external_relationships':external,'embeddings':embeddings,'diagram_parts':[p for p in z.namelist() if p.startswith('ppt/diagrams/')],'slides':slides}
 (out/'pptx-object-inventory.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
 (out/'pptx-complete-text.txt').write_text('\n\n'.join(f"=== ORIGINAL SLIDE {s['sequence']} hidden={s['hidden']} ===\n{s['text']}\nNOTES:\n{s['notes']}" for s in slides),encoding='utf-8')
 print(json.dumps({k:v for k,v in report.items() if k!='slides'},ensure_ascii=False,indent=2))
