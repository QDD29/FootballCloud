from pathlib import Path
import json,hashlib
r=Path(__file__).resolve().parent
m=json.loads((r/'parts-manifest.json').read_text(encoding='utf-8'))
out=r/m['output']
if out.exists():raise SystemExit('Output already exists; keep existing file and choose a fresh directory.')
h=hashlib.sha256()
for p in m['parts']:
 f=r/p['name'];d=hashlib.sha256()
 with f.open('rb') as s:
  for b in iter(lambda:s.read(1048576),b''):d.update(b)
 if f.stat().st_size!=p['bytes'] or d.hexdigest()!=p['sha256']:raise SystemExit('Part validation failed: '+p['name'])
with out.open('xb') as dest:
 for p in m['parts']:
  with (r/p['name']).open('rb') as s:
   for b in iter(lambda:s.read(1048576),b''):dest.write(b);h.update(b)
if h.hexdigest()!=m['sha256']:raise SystemExit('Full ZIP validation failed')
print('PASS:',out.name,'SHA256:',h.hexdigest())
