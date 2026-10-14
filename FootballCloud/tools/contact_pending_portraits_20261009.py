"""Render unintegrated or replaced original photos for primary visual review."""
import json
from pathlib import Path
from PIL import Image,ImageOps,ImageDraw,ImageFont
ROOT=Path(__file__).resolve().parents[1]
p=ROOT/'audit/integrity-20261009'
ledger=json.loads((p/'media-integration/integrated.json').read_text(encoding='utf8'))
for g in ['a','b']:
    rows=json.loads((p/f'portraits_{g}/ready-manifest.json').read_text(encoding='utf8'))
    rows=rows if isinstance(rows,list) else rows['entries']
    rows=[x for x in rows if x['system_id'] not in ledger or x['sha256']!=ledger[x['system_id']]['sha256']]
    for start in range(0,len(rows),9):
        sheet=Image.new('RGB',(1200,1020),'#ddd');draw=ImageDraw.Draw(sheet)
        for n,row in enumerate(rows[start:start+9]):
            im=ImageOps.exif_transpose(Image.open(row['local_original_path'])).convert('RGBA')
            im.thumbnail((394,298));x=n%3*400;y=n//3*340
            sheet.paste(im,(x+(400-im.width)//2,y),im)
            draw.text((x+5,y+301),row['name'],font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',18),fill='black')
            draw.text((x+5,y+322),row['system_id'],fill='black')
        sheet.save(p/f'media-integration/{g}-pending-originals-{start//9+1}.jpg')
    print(g,len(rows))
    (p/f'media-integration/{g}-pending-originals.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf8')
