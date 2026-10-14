"""Verify a fresh media resolver report against originals and deployed HTTP bytes.

Run audit_media_baseline_20261009.cjs with a new report name first. This script
keeps missing records visible and does not alter any mapping or original file.
"""
import argparse, hashlib, json, urllib.request, urllib.parse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT=Path(__file__).resolve().parents[1]
AUDIT=ROOT/'audit/integrity-20261009'
WEB=ROOT/'football-portal/src/main/webapp'
BASE='http://127.0.0.1:8088/football-portal/'

def read_url(url):
    with urllib.request.urlopen(url, timeout=45) as response:
        return response.status, response.read()

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--report',required=True)
    parser.add_argument('--contacts',action='store_true')
    args=parser.parse_args()
    assert args.report.replace('-','').isalnum()
    data=json.loads((AUDIT/(args.report+'.json')).read_text(encoding='utf-8'))
    output=AUDIT/('verification-'+args.report);output.mkdir(exist_ok=True)
    rows=[dict(p,namespace=ns) for ns in ['real','ability'] for p in data[ns]]
    failures=[];assets={}
    for row in rows:
        ident=row.get('id') or row['gamePlayerId'];asset=row.get('portrait')
        if not asset:
            failures.append({'id':ident,'kind':'missing_portrait'});continue
        entry=assets.setdefault(asset,{'asset':asset,'ids':[]})
        entry['ids'].append(ident)
    def verify(entry):
        asset=entry['asset'];path=WEB/asset
        try:
            payload=path.read_bytes()
            with Image.open(path) as im:
                im.load();entry.update(size=list(im.size),format=im.format)
            entry['sha256']=hashlib.sha256(payload).hexdigest()
            status,remote=read_url(BASE+asset)
            entry.update(http_status=status,http_sha256=hashlib.sha256(remote).hexdigest())
            if remote!=payload:entry['error']='deployed_bytes_differ'
            crop=data['crops'].get(asset)
            if crop:
                x,y,w,h=crop['rect'];width,height=crop['size']
                if crop['size']!=entry['size'] or min(x,y)<0 or min(w,h)<=0 or x+w>width or y+h>height:
                    entry['error']='invalid_crop_bounds'
        except Exception as exc:entry['error']=type(exc).__name__+': '+str(exc)
        return entry
    with ThreadPoolExecutor(max_workers=8) as pool:
        checked=list(pool.map(verify,assets.values()))
    failures.extend({'asset':x['asset'],'kind':x['error']} for x in checked if x.get('error'))
    duplicate_hashes={}
    for entry in checked:
        for ident in entry['ids']:
            if 'sha256' in entry:duplicate_hashes.setdefault((ident.split(':')[0],entry['sha256']),set()).add(ident)
    duplicates=[{'namespace':k[0],'sha256':k[1],'ids':sorted(v)} for k,v in duplicate_hashes.items() if len(v)>1]
    ledger=json.loads((AUDIT/'media-integration/integrated.json').read_text(encoding='utf-8'))
    for ident,row in ledger.items():
        original=Path(row['local_original_path'])
        if not original.exists() or hashlib.sha256(original.read_bytes()).hexdigest()!=row['sha256']:
            failures.append({'id':ident,'kind':'original_provenance_hash_mismatch'})
        if not all(row.get(k) for k in ['profile_url','image_url','identity_evidence','final_review','crop']):
            failures.append({'id':ident,'kind':'incomplete_new_portrait_evidence'})
        if row.get('media_kind')=='AI_DERIVED':
            reference=row.get('reference_original',{})
            reference_path=Path(reference.get('path',''))
            if not reference_path.is_file() or hashlib.sha256(reference_path.read_bytes()).hexdigest()!=reference.get('sha256'):
                failures.append({'id':ident,'kind':'generated_reference_hash_mismatch'})
            if row.get('crop',{}).get('mediaKind')!='AI_DERIVED' or not row.get('generation_evidence'):
                failures.append({'id':ident,'kind':'unlabelled_generated_portrait'})
    if args.contacts:
        contacts=output/'teams';contacts.mkdir(exist_ok=True)
        font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',14)
        real={r['id']:r for r in data['real']}
        season=data['seasons'][0]['id']
        for team in data['teams']:
            roster=[];page=1
            while True:
                url=BASE+'api/v1/teams/'+urllib.parse.quote(team['id'],safe='')+'/players?associationType=SEASON_ROSTER&seasonId='+urllib.parse.quote(season,safe='')+'&pageSize=100&page='+str(page)
                response=json.loads(read_url(url)[1]);batch=response['data']
                batch=batch if isinstance(batch,list) else batch['items'];roster.extend(batch)
                if len(batch)<100:break
                page+=1
            (contacts/(team['id'].split(':')[-1]+'-roster.json')).write_text(json.dumps(roster,ensure_ascii=False,indent=2),encoding='utf-8')
            players=[r.get('player',r) for r in roster]
            for start in range(0,len(players),24):
                sheet=Image.new('RGB',(1200,1020),'#edf0f5');draw=ImageDraw.Draw(sheet)
                draw.text((10,8),team['name']+' - season observed roster',font=font,fill='black')
                for n,player in enumerate(players[start:start+24]):
                    p=real[player['id']];x=n%6*200;y=40+n//6*240
                    asset=p.get('portrait')
                    if asset and (WEB/asset).exists():
                        with Image.open(WEB/asset) as im:
                            im=im.convert('RGBA');crop=data['crops'].get(asset)
                            if crop:
                                a,b,w,h=crop['rect'];im=im.crop((a,b,a+w,b+h))
                            im.thumbnail((184,180));sheet.paste(im,(x+(200-im.width)//2,y),im)
                    else:draw.text((x+8,y+80),'MISSING',font=font,fill='red')
                    draw.text((x+4,y+187),p['name'][:25],font=font,fill='black')
                    draw.text((x+4,y+210),p['id'],font=font,fill='black')
                sheet.save(contacts/(team['id'].split(':')[-1]+'-'+str(start//24+1)+'.jpg'),quality=94)
    summary={'observedUtc':datetime.now(timezone.utc).isoformat(),'input':args.report,
             'real':len(data['real']),'ability':len(data['ability']),
             'missingReal':sum(not x.get('portrait') for x in data['real']),
             'missingAbility':sum(not x.get('portrait') for x in data['ability']),
             'uniqueAssets':len(checked),'newPortraitRecords':len(ledger),
             'generatedPortraitRecords':sum(row.get('media_kind')=='AI_DERIVED' for row in ledger.values()),
             'failedAssets':sum(bool(x.get('error')) for x in checked),
             'sameNamespaceDuplicateHashes':duplicates,'failures':failures,
             'contactsGenerated':args.contacts,'contactsVisualReview':'pending' if args.contacts else 'not_generated'}
    (output/'assets.json').write_text(json.dumps(checked,ensure_ascii=False,indent=2),encoding='utf-8')
    (output/'summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({k:v for k,v in summary.items() if k not in ['failures','sameNamespaceDuplicateHashes']},ensure_ascii=True))
    print('Failures:',len(failures),'same-namespace duplicate hashes:',len(duplicates))

if __name__=='__main__':main()
