from pathlib import Path
from hashlib import sha256
import json, zipfile, posixpath, xml.etree.ElementTree as ET
from pypdf import PdfReader

root = Path(__file__).resolve().parents[3]
source = root / '老师下发的参考资料和作业'
out = Path(__file__).resolve().parent
ns = {'a': 'http://schemas.openxmlformats.org/drawingml/2006/main'}
manifest = []
for f in sorted(source.rglob('*')):
    if not f.is_file():
        continue
    item = {'file': str(f), 'sha256': sha256(f.read_bytes()).hexdigest(), 'bytes': f.stat().st_size}
    sections = []
    if f.suffix.lower() == '.pdf':
        reader = PdfReader(f)
        for i, page in enumerate(reader.pages, 1):
            text = page.extract_text() or ''
            sections.append({'page': i, 'text': text, 'images': len(page.images)})
        item['pages'] = len(sections)
    elif f.suffix.lower() == '.pptx':
        with zipfile.ZipFile(f) as z:
            rels = {r.get('Id'): r.get('Target') for r in ET.fromstring(z.read('ppt/_rels/presentation.xml.rels'))}
            presentation = ET.fromstring(z.read('ppt/presentation.xml'))
            names = [posixpath.normpath('ppt/' + rels[s.get('{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id')]) for s in presentation.findall('.//{http://schemas.openxmlformats.org/presentationml/2006/main}sldId')]
            for i, name in enumerate(names, 1):
                el = ET.fromstring(z.read(name))
                paragraphs = [''.join(t.text or '' for t in p.findall('.//a:t', ns)) for p in el.findall('.//a:p', ns)]
                text = '\n'.join(p for p in paragraphs if p)
                slide_rels = posixpath.dirname(name) + '/_rels/' + posixpath.basename(name) + '.rels'
                note = None
                if slide_rels in z.namelist():
                    for r in ET.fromstring(z.read(slide_rels)):
                        if r.get('Type', '').endswith('/notesSlide'):
                            note = posixpath.normpath(posixpath.dirname(name) + '/' + r.get('Target'))
                if note and note in z.namelist():
                    notes = ET.fromstring(z.read(note))
                    text += '\n[NOTES]\n' + '\n'.join(t.text or '' for t in notes.findall('.//a:t', ns))
                sections.append({'slide': i, 'part': name, 'text': text, 'pictures': len(el.findall('.//{http://schemas.openxmlformats.org/presentationml/2006/main}pic')), 'hidden': el.get('show') == '0'})
            for name in z.namelist():
                if name.endswith('.xml') and name.startswith(('ppt/diagrams/data', 'ppt/charts/chart', 'ppt/comments/')):
                    el = ET.fromstring(z.read(name))
                    sections.append({'part': name, 'text': '\n'.join(t.text or '' for t in el.iter() if t.tag.rsplit('}', 1)[-1] in ('t','v','text'))})
        item['slides'] = len(names)
    if sections:
        stem = f.stem
        (out / (stem + '.json')).write_text(json.dumps(sections, ensure_ascii=False, indent=2), encoding='utf-8')
        (out / (stem + '.txt')).write_text('\n\n'.join(f'=== {s.get("page", s.get("slide", s.get("part")))} ===\n{s["text"]}' for s in sections), encoding='utf-8')
        item['chars'] = sum(len(s['text']) for s in sections)
        item['short_sections'] = [s.get('page',s.get('slide',s.get('part'))) for s in sections if len(s['text'].strip()) < 60]
    manifest.append(item)
(out / 'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps(manifest, ensure_ascii=False, indent=2))
