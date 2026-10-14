"""Read-only A original-image contact sheets and saved source binding checks."""
from pathlib import Path
from PIL import Image,ImageOps,ImageFont,ImageDraw
from datetime import datetime,timezone
import json,hashlib,html,re,urllib.parse
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]; A=PROJECT/'audit/integrity-20261009/portraits_a'
raw=(A/'ready-manifest.json').read_bytes(); rows=json.loads(raw)
(OUT/'portraits-a-review-input.json').write_bytes(raw)
font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',16); cells=[]; checks=[]
sources=list(A.glob('**/*.html'))
texts={p:html.unescape(p.read_text(encoding='utf-8',errors='replace')) for p in sources}
for i,r in enumerate(rows,1):
    p=Path(r['local_original_path']);im=Image.open(p); im.load(); original=p.read_bytes();visual=ImageOps.exif_transpose(im).convert('RGBA'); visual.thumbnail((290,245))
    bg=Image.new('RGBA',visual.size,'white');bg.alpha_composite(visual)
    cell=Image.new('RGB',(300,300),'#ededed');cell.paste(bg.convert('RGB'),((300-visual.width)//2,(245-visual.height)//2));d=ImageDraw.Draw(cell)
    d.text((5,251),str(i)+' '+r['system_id'],font=font,fill='black');d.text((5,276),r['name'],font=font,fill='black');cells.append(cell)
    base=urllib.parse.unquote(urllib.parse.urlparse(r['image_url']).path).rsplit('/',1)[-1]; pagehits=[]
    for source,text in texts.items():
        if len(base)>3 and base in text:
            m=text.index(base); title=re.search(r'<title[^>]*>(.*?)</title>',text,re.S)
            pagehits.append(dict(path=str(source.relative_to(PROJECT)),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),title=title.group(1).strip() if title else None,imageContext=text[max(0,m-180):m+len(base)+200]))
    checks.append(dict(index=i,system_id=r['system_id'],name=r['name'],originalSha256=hashlib.sha256(original).hexdigest(),manifestSha256=r['sha256'],hashMatches=hashlib.sha256(original).hexdigest()==r['sha256'],size=list(im.size),exifOrientation=im.getexif().get(274),contactSheet='portraits-a-cross-contact-'+str((i-1)//12+1)+'.jpg',sourcePagesWithImage=pagehits))
for first in range(0,len(cells),12):
    sheet=Image.new('RGB',(900,1200),'#ededed')
    for n,cell in enumerate(cells[first:first+12]): sheet.paste(cell,((n%3)*300,(n//3)*300))
    sheet.save(OUT/('portraits-a-cross-contact-'+str(first//12+1)+'.jpg'),quality=95)
(OUT/'portraits-a-source-precheck.json').write_text(json.dumps(dict(observedUtc=datetime.now(timezone.utc).isoformat(),manifestSha256=hashlib.sha256(raw).hexdigest(),count=len(rows),sourceFiles=len(sources),items=checks),ensure_ascii=False,indent=2),encoding='utf-8')
print('A frozen',len(rows),'source files',len(sources),'hash failures',sum(not r['hashMatches'] for r in checks))
for r in checks: print(r['index'],r['system_id'],r['name'],'asset source pages',len(r['sourcePagesWithImage']))
