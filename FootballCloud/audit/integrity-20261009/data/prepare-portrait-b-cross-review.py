"""Generate visual review contact sheets from a frozen copy of B's ready manifest."""
from pathlib import Path
from datetime import datetime,timezone
from PIL import Image,ImageOps,ImageDraw,ImageFont
import json,hashlib,re,html,urllib.parse,sys
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]; B=PROJECT/'audit/integrity-20261009/portraits_b'
raw=(B/'ready-manifest.json').read_bytes(); manifest=json.loads(raw)
incremental='--incremental' in sys.argv
already={}
if incremental:
    report=OUT/'portraits-b-cross-review.json'
    if report.exists():
        already.update({r['system_id']:r['sha256'] for r in json.loads(report.read_text(encoding='utf-8'))['entries'] if r.get('visualOriginalViewed')})
    (OUT/('portraits-b-review-input-'+str(manifest['count'])+'.json')).write_bytes(raw)
else: (OUT/'portraits-b-review-input.json').write_bytes(raw)
target_rows=[r for r in manifest['entries'] if already.get(r['system_id']) != r['sha256']]
prefix='portraits-b-cross-contact-new-'+str(manifest['count'])+'-' if incremental else 'portraits-b-cross-contact-'
font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',17)
cells=[]; evidence=[]
for i,row in enumerate(target_rows,1):
    p=Path(row['local_original_path']); original=p.read_bytes(); im=Image.open(p); im.load()
    cell=Image.new('RGB',(400,360),'#ededed'); d=ImageDraw.Draw(cell)
    displayed=ImageOps.exif_transpose(im).convert('RGBA'); displayed.thumbnail((390,300))
    white=Image.new('RGBA',displayed.size,'white'); white.alpha_composite(displayed)
    cell.paste(white.convert('RGB'),((400-displayed.width)//2,(305-displayed.height)//2))
    d.text((8,310),str(i)+' | '+row['system_id'].rsplit(':',1)[-1],font=font,fill='black')
    d.text((8,332),row['name'],font=font,fill='black'); cells.append(cell)
    code=row['source_id']; base=urllib.parse.unquote(urllib.parse.urlparse(row['image_url']).path).rsplit('/',1)[-1]
    local=[]
    for page in list(B.glob(code+'*.html'))+list(B.glob('roster-*.html')):
        text=html.unescape(page.read_text(encoding='utf-8',errors='replace'))
        title=re.search(r'<title[^>]*>(.*?)</title>',text,re.S)
        pattern=base if len(base)>3 else row['image_url'].split('?')[0]
        matches=list(re.finditer(re.escape(pattern),text))
        name_tokens=[t for t in re.split(r'\W+',row['name']) if len(t)>3]
        if matches or any(t.lower() in text.lower() for t in name_tokens):
            local.append(dict(path=str(page.relative_to(PROJECT)),sha256=hashlib.sha256(page.read_bytes()).hexdigest(),title=html.unescape(title.group(1)).strip() if title else None,imageAssetFound=bool(matches),imageContexts=[text[max(0,m.start()-140):m.end()+180] for m in matches[:2]],nameTokensFound=[t for t in name_tokens if t.lower() in text.lower()]))
    evidence.append(dict(index=i,system_id=row['system_id'],name=row['name'],profileUrl=row['profile_url'],imageUrl=row['image_url'],originalPath=str(p),actualSha256=hashlib.sha256(original).hexdigest(),manifestSha256=row['sha256'],hashMatches=hashlib.sha256(original).hexdigest()==row['sha256'],rawSize=list(im.size),manifestSize=row['size'],exifOrientation=im.getexif().get(274),mode=im.mode,contactSheet=prefix+str((i-1)//6+1)+'.jpg',localPages=local))
for first in range(0,len(cells),6):
    sheet=Image.new('RGB',(1200,720),'#ededed')
    for offset,cell in enumerate(cells[first:first+6]): sheet.paste(cell,((offset%3)*400,(offset//3)*360))
    sheet.save(OUT/(prefix+str(first//6+1)+'.jpg'),quality=95)
destination=OUT/('portraits-b-source-precheck-'+str(manifest['count'])+'.json' if incremental else 'portraits-b-source-precheck.json')
destination.write_text(json.dumps(dict(observedUtc=datetime.now(timezone.utc).isoformat(),manifestSha256=hashlib.sha256(raw).hexdigest(),count=len(evidence),items=evidence),ensure_ascii=False,indent=2),encoding='utf-8')
print('Frozen',len(cells),'images; pages',(len(cells)+5)//6)
for r in evidence: print(r['index'],r['system_id'],r['name'],r['rawSize'],'hash',r['hashMatches'],'assetHTML',[p['path'] for p in r['localPages'] if p['imageAssetFound']])
