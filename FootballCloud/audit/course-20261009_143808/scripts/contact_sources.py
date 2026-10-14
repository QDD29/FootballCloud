from pathlib import Path
from PIL import Image, ImageOps, ImageDraw
import re,json
ROOT=Path(__file__).resolve().parents[1]
out=ROOT/'source'/'contacts';out.mkdir(exist_ok=True)
ledger=[]
for d in (ROOT/'source').glob('S*'):
 images=sorted(d.glob('page-*.png'),key=lambda p:int(re.search(r'(\d+)\.png',p.name)[1]))
 for k in range(0,len(images),6):
  batch=images[k:k+6];sheet=Image.new('RGB',(2700,2100),'#dddddd');draw=ImageDraw.Draw(sheet)
  for j,p in enumerate(batch):
   im=Image.open(p).convert('RGB');im.thumbnail((900,660));x=(j%3)*900;y=(j//3)*1050
   # preserve source aspect and give all pages sufficient room (portrait source too)
   if im.height < 660: pass
   sheet.paste(im,(x,y+30));draw.text((x+10,y+8),f'{d.name} original page/slide {int(re.search(r"(\d+)\.png",p.name)[1])}',fill='black')
  dest=out/f'{d.name}-{k+1:03}-{k+len(batch):03}.jpg';sheet.crop((0,0,2700,1750)).save(dest,quality=93)
  ledger.append({'contact':str(dest),'sources':[str(p) for p in batch],'viewed':False})
(out/'index.json').write_text(json.dumps(ledger,ensure_ascii=False,indent=2),encoding='utf-8')
print('contact sheets:',len(ledger))
