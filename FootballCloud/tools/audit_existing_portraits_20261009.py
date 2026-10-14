"""Audit every resolved live-directory image against local source IDs and bytes."""
import csv, hashlib, io, json, re, unicodedata, zipfile
from collections import defaultdict
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/existing'
OUT.mkdir(parents=True,exist_ok=True)
B=json.loads((OUT.parent/'baseline.json').read_text(encoding='utf-8'))
WEB=ROOT/'football-portal/src/main/webapp'
norm=lambda s:re.sub(r'[^a-z0-9]','',unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode().lower())
with zipfile.ZipFile(ROOT.parent/'球员球队联赛资源数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip') as z:
    member=next(n for n in z.namelist() if n.endswith('/image_link_index.csv'))
    images={r['object_id']:r for r in csv.DictReader(io.StringIO(z.read(member).decode('utf-8-sig'))) if r['kind']=='player_portrait'}
links={r['real_id']:r for r in csv.DictReader((ROOT/'audit/unified-data-20260928/player_resource_links.csv').open(encoding='utf-8-sig'))}
teams={r['id']:r['name'] for r in B['teams']}
records=[];byhash=defaultdict(list)
for p in B['real']+B['ability']:
    ident=p.get('id') or p['gamePlayerId'];asset=p['portrait'];link=links.get(ident,{})
    record={'id':ident,'name':p['name'],'asset':asset,'source_name':None,'identity_check':'missing','decode':'missing','team':'; '.join(teams.get('REAL:PL:TEAM:'+t,t) for t in filter(None,link.get('fpl_team_codes',link.get('pl_team_id','')).split(';')))}
    if asset:
        f=WEB/asset
        try:
            with Image.open(f) as im:im.load();record.update(decode='ok',format=im.format,size=list(im.size))
            record['sha256']=hashlib.sha256(f.read_bytes()).hexdigest();byhash[record['sha256']].append(ident)
            if '/real-heads/' in asset:
                record['identity_check']='exact_PL_source_ID' if asset.endswith('p'+ident.rsplit(':',1)[-1]+'.png') else 'review_required'
            else:
                fc=re.search(r'p(\d+)\.png$',asset).group(1);source=images.get(fc,{})
                record['source_name']=source.get('player_name');record['resource_id']=fc
                record['identity_check']='same_FC_source_ID' if ident=='GAME:FC26:PLAYER:'+fc else 'exact_normalized_name' if norm(p['name'])==norm(source.get('player_name','')) else 'alias_review_required'
        except Exception as e:record['decode']=str(e)
    records.append(record)
duplicates=[]
for sha,ids in byhash.items():
    if len(ids)>1:
        bynamespace=defaultdict(list)
        for ident in ids:bynamespace[ident.split(':')[0]].append(ident)
        if any(len(v)>1 for v in bynamespace.values()):duplicates.append({'sha256':sha,'ids':ids})
font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',15)
small=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',12)
visible=sorted([r for r in records if r['id'].startswith('REAL:') and r['decode']=='ok'],key=lambda r:(r['team'],r['name']))
sheets=[]
for start in range(0,len(visible),48):
    page=visible[start:start+48];sheet=Image.new('RGB',(1440,8*200),'#f0eff4');d=ImageDraw.Draw(sheet)
    for n,r in enumerate(page):
        x=(n%6)*240;y=(n//6)*200
        with Image.open(WEB/r['asset']) as original:
            original=original.convert('RGBA');crop=B['crops'].get(r['asset'])
            if crop:
                a,b,w,h=crop['rect'];original=original.crop((a,b,a+w,b+h))
            original.thumbnail((160,140));sheet.paste(original,(x+40+(160-original.width)//2,y),original)
        name=r['name'];d.text((x+5,y+140),name[:31],font=font,fill='#222222')
        d.text((x+5,y+161),r['id'].replace('REAL:PL:PLAYER:','PL '),font=small,fill='#333333')
        d.text((x+5,y+177),r['team'][:36],font=small,fill='#444444')
    name=f'existing-contact-{start//48+1:02d}.jpg';sheet.save(OUT/name,quality=90);sheets.append(name)
(OUT/'records.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf-8')
summary={'records':len(records),'resolved':sum(r['decode']=='ok' for r in records),'decode_failures':[r for r in records if r['asset'] and r['decode']!='ok'],'same_namespace_duplicate_images':duplicates,'alias_reviews':[r for r in records if r['identity_check']=='alias_review_required'],'sheets':sheets,'visual_review':'pending'}
(OUT/'summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({k:(len(v) if isinstance(v,list) else v) for k,v in summary.items()},ensure_ascii=False))
