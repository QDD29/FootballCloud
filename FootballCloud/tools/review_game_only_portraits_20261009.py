import json
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/existing'
rows=json.loads((OUT/'records.json').read_text(encoding='utf-8'))
real={r['asset'] for r in rows if r['id'].startswith('REAL:')}
game=[r for r in rows if r['id'].startswith('GAME:') and r['asset'] and r['asset'] not in real]
sheet=Image.new('RGB',(1200,600),'#eeeef2');d=ImageDraw.Draw(sheet)
font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',15)
for n,r in enumerate(game):
    x=n%6*200;y=n//6*200
    with Image.open(ROOT/'football-portal/src/main/webapp'/r['asset']) as im:
        im=im.convert('RGBA');im.thumbnail((150,145));sheet.paste(im,(x+25,y),im)
    d.text((x+5,y+146),r['name'][:25],font=font,fill='#222')
    d.text((x+5,y+168),r['id'].replace('GAME:FC26:PLAYER:','FC '),font=font,fill='#222')
sheet.save(OUT/'existing-game-only.jpg',quality=92)
(OUT/'game-only.json').write_text(json.dumps(game,ensure_ascii=False,indent=2),encoding='utf-8')
print(len(game))
