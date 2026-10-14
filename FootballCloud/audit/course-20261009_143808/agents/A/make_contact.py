from pathlib import Path
from PIL import Image, ImageDraw
import sys
root=Path(__file__).parents[2]/'source'
out=Path(__file__).parent/'contacts';out.mkdir(exist_ok=True)
for sid in sys.argv[1:]:
 files=sorted((root/sid).glob('page-*.png'))
 for k in range(0,len(files),4):
  canvas=Image.new('RGB',(2000,1210),'white');d=ImageDraw.Draw(canvas)
  for j,p in enumerate(files[k:k+4]):
   im=Image.open(p).convert('RGB');im.thumbnail((1000,560))
   x=(j%2)*1000;y=(j//2)*605
   d.text((x+8,y+5),sid+' '+p.stem,fill='black')
   canvas.paste(im,(x,y+30))
  canvas.save(out/f'{sid}-{k+1:03}-{min(k+4,len(files)):03}.jpg',quality=95)
 print(sid,len(files))
