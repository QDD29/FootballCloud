from pathlib import Path
import zipfile,json,xml.etree.ElementTree as ET,posixpath
root=Path(__file__).resolve().parents[1]; items=json.loads((root/'source/S4/pages.json').read_text(encoding='utf-8')); meta=json.loads((root/'source/manifest.json').read_text(encoding='utf-8'))[3]
ns={'a':'http://schemas.openxmlformats.org/drawingml/2006/main'}
with zipfile.ZipFile(meta['path']) as z:
 for item in items:
  node=ET.fromstring(z.read(item['part'])); txt='\n'.join(''.join(t.text or '' for t in p.findall('.//a:t',ns)) for p in node.findall('.//a:p',ns))
  notes=[]
  for rel in item['relationships']:
   if rel['Type'].endswith('/notesSlide'):
    node=ET.fromstring(z.read(posixpath.normpath(posixpath.dirname(item['part'])+'/'+rel['Target'])));notes=[''.join(t.text or '' for t in p.findall('.//a:t',ns)) for p in node.findall('.//a:p',ns)]
  item['paragraph_text']=txt;item['paragraph_notes']=notes
  (root/'source/S4'/f'paragraph-{item["page"]:03}.txt').write_text(txt+'\nNOTES:\n'+'\n'.join(notes),encoding='utf-8')
 (root/'source/S4/all-paragraphs.txt').write_text('\n\n'.join(f'===== S4 PAGE {p["page"]} hidden={p["hidden"]} =====\n'+p['paragraph_text']+'\nNOTES:\n'+'\n'.join(p['paragraph_notes']) for p in items),encoding='utf-8')
