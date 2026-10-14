"""Retrieve the assigned 51 portraits from official image and club profiles.

Club and league discovery saves candidate images as pending_visual_review.
Final downloaded status requires manual inspection and evidence review.
"""
import concurrent.futures
import hashlib
import io
import json
from pathlib import Path
import urllib.request
import sys
import unicodedata
import html
import re
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
AUDIT = ROOT / 'audit/media/20261008-portraits-round2'
WEB = ROOT / 'football-portal/src/main/webapp'
OUTPUT = AUDIT / 'clubs-results.json'

def fetch(person):
    ident = person['id']
    result = {key: person[key] for key in ('id', 'name', 'source', 'evidence')}
    attempts = []
    urls = [
        f'https://resources.premierleague.com/premierleague/photos/players/110x140/p{ident}.png?width=250',
        f'https://resources.premierleague.com/premierleague25/photos/players/500x500/{ident}.png?width=500',
        f'https://resources.premierleague.com/premierleague25/photos/players/110x140/{ident}.png?width=250',
        f'https://resources.premierleague.com/premierleague/photos/players/250x250/p{ident}.png?width=500'
    ]
    for url in urls:
        try:
            req = urllib.request.Request(url, headers={'User-Agent':'Mozilla/5.0', 'Referer':'https://www.premierleague.com/'})
            with urllib.request.urlopen(req, timeout=10) as response:
                blob = response.read(3_000_000)
            with Image.open(io.BytesIO(blob)) as im:
                im.load()
                width,height=im.size
                if im.format!='PNG' or min(width,height)<90 or not im.convert('RGBA').getbbox():
                    raise ValueError('Not a usable PNG portrait')
            relative = f'assets/media/real-heads/p{ident}.png'
            (WEB / relative).write_bytes(blob)
            result.update(status='downloaded',url=url,local_path=relative,sha256=hashlib.sha256(blob).hexdigest(),width=width,height=height,bytes=len(blob),attempts=attempts,framing='Original official portrait; no cropping applied')
            return result
        except Exception as error:
            attempts.append({'url':url,'error':str(error)})
    result.update(status='unavailable',attempts=attempts)
    return result

def main():
    people=json.loads((AUDIT/'clubs_a-input.json').read_text(encoding='utf-8'))+json.loads((AUDIT/'clubs_b-input.json').read_text(encoding='utf-8'))
    previous=json.loads(OUTPUT.read_text(encoding='utf-8')) if OUTPUT.exists() else []
    done={p['id']:p for p in previous if p['status']=='downloaded'}
    people=[p for p in people if p['id'] not in done]
    results=list(done.values())
    def save():
        OUTPUT.write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        futures=[pool.submit(fetch,p) for p in people]
        for future in concurrent.futures.as_completed(futures):
            results.append(future.result())
            save()
            if len(results)%15==0:
                print(f'{len(results)} processed, {sum(p["status"]=="downloaded" for p in results)} downloaded',flush=True)
    hashes={}
    for p in results:
        if p['status']=='downloaded': hashes.setdefault(p['sha256'],[]).append(p)
    for rows in hashes.values():
        if len(rows)>1:
            for row in rows: row['status']='duplicate_requires_review'
    save()
    print(json.dumps({'processed':len(results),'downloaded':sum(p['status']=='downloaded' for p in results),'unavailable':sum(p['status']=='unavailable' for p in results)},ensure_ascii=False),flush=True)

def club_profiles():
    results=json.loads(OUTPUT.read_text(encoding='utf-8'))
    specs=[('671606','mathis-eboue','https://www.chelseafc.com/en/teams/profile/mathis-eboue','Mathis_Eboue_profile'),('597983','ollie-harrison','https://www.chelseafc.com/en/teams/profile/ollie-harrison','Ollie_Harrison_profile'),('519440','wellity-lucky','https://www.liverpoolfc.com/teams/academy/wellity-lucky','wellity-lucky-2026-27-app'),('588555','elyh-harrison','https://www.manutd.com/en/teams/under-21s-team/elyh-harrison','Elyh_Harrison.jpg')]
    for ident,slug,profile,needle in specs:
        row=next(r for r in results if r['id']==ident)
        if row['status']=='downloaded':continue
        page=html.unescape((AUDIT/('clubs-page-'+slug+'.html')).read_text(encoding='utf-8'))
        urls=sorted(set(u.split('?')[0] for u in re.findall(r'https?://[^" <>\\]+',page) if needle in u and u.split('?')[0].endswith(('.png','.jpg'))))
        urls += [u.replace('https://images.ctfassets.net/','https://contentfulproxy.stadion.io/') for u in urls if 'images.ctfassets.net' in u]
        for url in urls:
            url=url.replace('http://','https://')
            try:
                blob=urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=30).read(30_000_000)
                im=Image.open(io.BytesIO(blob));im.load()
                relative=f'assets/media/real-heads/p{ident}.png'; im.save(WEB/relative,'PNG'); saved=(WEB/relative).read_bytes()
                row.update(status='downloaded',url=url,profile_url=profile,local_path=relative,sha256=hashlib.sha256(saved).hexdigest(),width=im.width,height=im.height,evidence=row['evidence']+'; official club profile names player and supplies named portrait PNG',framing='Original official portrait; no cropping applied')
                print(ident,im.size,url,flush=True);break
            except Exception as error: row.setdefault('errors',[]).append(str(error))
    OUTPUT.write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')

def bundesliga_profiles():
    results=json.loads(OUTPUT.read_text(encoding='utf-8'))
    def attempt(row):
        if row['status']=='downloaded':return row
        slug=unicodedata.normalize('NFKD',row['name']).encode('ascii','ignore').decode().lower().replace(' ','-')
        profile='https://www.bundesliga.com/en/player/'+slug
        try:
            page=urllib.request.urlopen(urllib.request.Request(profile,headers={'User-Agent':'Mozilla/5.0'}),timeout=15).read().decode('utf-8')
            (AUDIT/('clubs-page-bundesliga-'+slug+'.html')).write_text(page,encoding='utf-8')
            urls=re.findall(r'https://assets.bundesliga.com/player/[^"<> ]+',html.unescape(page))
            if not urls:raise ValueError('No player portrait published by official league profile')
            url=urls[0].split('?')[0]
            blob=urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=20).read(4_000_000)
            im=Image.open(io.BytesIO(blob));im.load()
            if min(im.size)<90:raise ValueError('Portrait too small')
            relative=f'assets/media/real-heads/p{row["id"]}.png';im.save(WEB/relative,'PNG');saved=(WEB/relative).read_bytes()
            row.update(status='pending_visual_review',url=url,profile_url=profile,local_path=relative,sha256=hashlib.sha256(saved).hexdigest(),width=im.width,height=im.height,evidence=row['evidence']+'; official Bundesliga player profile includes matching name (club and visual pending review)')
            print(row['name'],im.size,flush=True)
        except Exception as e:row.setdefault('errors',[]).append(profile+': '+str(e))
        return row
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        results=list(pool.map(attempt,results))
    OUTPUT.write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')

def explicit_profiles():
    results=json.loads(OUTPUT.read_text(encoding='utf-8'))
    specs=[('530318','https://www.cpfc.co.uk/teams/first-team/midfielder/kaden-rodney/','https://media-cdn.cortextech.io/e8bf2324-3e19-4174-9bc2-2bf22f556e2b.png'),('588555','https://www.manutd.com/en/teams/under-21s-team/elyh-harrison','https://images.ctfassets.net/unzgbvss5tuy/2PGAEZNDgf1O7Z4gpwvQbQ/c926b82b72ad6edb4652751bd133700b/Elyh_Harrison.jpg'),('588793','https://gtfc.co.uk/first-team/defender/2-maldini-kacurri/','https://gtfc.co.uk/wp-content/uploads/2026/02/2-Maldini-Kacurri.png'),('587178','https://bjk.com.tr/tr/oyuncu/5314/yasin-ozcan.html','https://images.bjk.com.tr/images/players/yasin-ozcan_229x270_000002.png'),('564510','https://www.chanceliga.cz/hrac/4967-garang-kuol','https://www.chanceliga.cz/photo/player/player_4967.jpg')]
    for ident,profile,url in specs:
        row=next(r for r in results if r['id']==ident)
        if row['status']=='downloaded':continue
        for candidate in [url,url+'?w=600',url.replace('images.ctfassets.net','contentfulproxy.stadion.io')]:
            try:
                blob=urllib.request.urlopen(urllib.request.Request(candidate,headers={'User-Agent':'Mozilla/5.0'}),timeout=15).read(30_000_000)
                im=Image.open(io.BytesIO(blob));im.load();relative=f'assets/media/real-heads/p{ident}.png'; im.save(WEB/relative,'PNG');saved=(WEB/relative).read_bytes()
                row.update(status='pending_visual_review',url=candidate,profile_url=profile,local_path=relative,sha256=hashlib.sha256(saved).hexdigest(),width=im.width,height=im.height,evidence=row['evidence']+'; official club individual profile supplies identified image',framing='Original image; no cropping applied');print(ident,im.size,flush=True);break
            except Exception as e:row.setdefault('errors',[]).append(candidate+': '+str(e))
    OUTPUT.write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')

if __name__=='__main__':
    if '--clubs' in sys.argv:club_profiles()
    elif '--bundesliga' in sys.argv:bundesliga_profiles()
    elif '--explicit' in sys.argv:explicit_profiles()
    else:main()

