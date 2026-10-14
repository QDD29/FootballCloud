"""Retry the assigned 95 source IDs against verified official image variants."""
import concurrent.futures
import hashlib
import io
import json
import re
import unicodedata
import html as html_module
import sys
from urllib.parse import unquote, urlparse, parse_qs
from pathlib import Path
import urllib.request
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
AUDIT = ROOT / 'audit/media/20261008-portraits-round2'
WEB = ROOT / 'football-portal/src/main/webapp'
OUTPUT = AUDIT / 'network-results.json'

def fetch(person, previous):
    ident = person['id']
    result = {key: person[key] for key in ('id', 'name', 'source', 'evidence')}
    attempts = list(previous.get('attempts', []))
    slug = re.sub(r'[^a-z0-9]+', '-', unicodedata.normalize('NFKD', person['name']).encode('ascii','ignore').decode().lower()).strip('-')
    profile_url = f'https://www.premierleague.com/en/players/{ident}/{slug}/overview'
    result['profile_url'] = profile_url
    urls = []
    try:
        req = urllib.request.Request(profile_url, headers={'User-Agent':'Mozilla/5.0'})
        with urllib.request.urlopen(req, timeout=12) as response:
            html = response.read(1_000_000).decode('utf-8')
        if f'data-player-id="{ident}"' not in html:
            raise ValueError('Official profile does not confirm requested source ID')
        result['profile_identity_verified'] = True
        urls = list(dict.fromkeys(re.findall(r'https://resources\.premierleague\.com/premierleague25/photos/players/[^"<>\s]*?/'+ident+r'\.png', html)))
        if not urls:
            raise ValueError('No ID-linked official portrait in profile')
        # Use only the image actually published on the identity-verified profile,
        # plus its official host alias. Previously failed guessed variants stay logged.
        urls += [u.replace('resources.premierleague.com', 'resources.premierleague.pulselive.com') for u in urls]
    except Exception as error:
        attempts.append({'url':profile_url,'error':str(error)})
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
    result.update(status='unavailable',attempts=attempts,errors=[a['error'] for a in attempts])
    return result

def main():
    people=json.loads((AUDIT/'network-input.json').read_text(encoding='utf-8'))
    previous=json.loads(OUTPUT.read_text(encoding='utf-8')) if OUTPUT.exists() else []
    prior={p['id']:p for p in previous}
    done={p['id']:p for p in previous if p['status']=='downloaded' or p.get('profile_identity_verified')}
    people=[p for p in people if p['id'] not in done]
    results=list(done.values())
    def save():
        OUTPUT.write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
    with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
        futures=[pool.submit(fetch,p,prior.get(p['id'],{})) for p in people]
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

CLUB_PROFILES = {
    'chelsea': ['611134:kendry-paez','567119:shumaira-mheuka','518335:max-merrick','611912:landon-emenalo','616286:ryan-kavuma-mcqueen','616252:charlie-holland','605319:luke-rawlings'],
    'wolves': ['476502:boubacar-traore','517179:alfie-pond','514362:temple-ojinnaka','560248:bastien-meupiyou','589507:leon-chiwome'],
    'spurs': ['536134:rio-kyerematen','536108:luca-gunter','547671:riley-owen','590035:yusuf-akhamrich','611917:luca-williams-barnett','623095:yang-min-hyeok','499173:harrison-dudziak'],
    'united': ['461537:dermot-mee'],
    'united_u21': ['559684:jack-moorhouse','556639:jayce-fitzgerald','576620:bendito-mantato','576634:jim-thwaites','576637:godwill-kukonki','618873:sekou-kone'],
    'united_u18': ['631106:ben-casey','664015:leon-routh','704232:george-brierley'],
    'palace': ['502988:danny-imray'],
    'fulham': ['591385:samuel-amissah','591384:george-king','619536:seth-ridgeon'],
}

def read_public(url):
    for attempt in range(2):
        try:
            req=urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0','Referer':'https://www.premierleague.com/'})
            with urllib.request.urlopen(req,timeout=12) as response:
                return response.read(50_000_000)
        except urllib.error.URLError as error:
            if attempt or '10054' not in str(error): raise

def club_fetch(row, club, slug):
    if row.get('rejected_candidate'):
        return row  # An official same-name resource failed visual identity review.
    ident=row['id']
    templates={
        'chelsea':'https://www.chelseafc.com/en/teams/profile/{slug}',
        'wolves':'https://www.wolves.co.uk/teams/mens-first-team/{slug}/',
        'spurs':'https://www.tottenhamhotspur.com/player/{ident}/{slug}',
        'united':'https://www.manutd.com/en/teams/mens-team/{slug}',
        'united_u21':'https://www.manutd.com/en/teams/under-21s-team/{slug}',
        'united_u18':'https://www.manutd.com/en/teams/under-18s-team/{slug}',
        'palace':'https://www.cpfc.co.uk/teams/first-team/defender/{slug}/',
        'fulham':'https://www.fulhamfc.com/players/under-21s/{slug}/',
    }
    profile=templates[club].format(ident=ident,slug=slug)
    attempts=row.setdefault('attempts',[])
    try:
        rawdoc=read_public(profile).decode('utf-8')
        doc=html_module.unescape(rawdoc)
        title=re.search(r'<title>(.*?)</title>',doc,re.S)
        if not title or not all(part in unicodedata.normalize('NFKD',title.group(1)).encode('ascii','ignore').decode().lower() for part in slug.split('-') if part not in ('min','hyeok')):
            raise ValueError('Club profile title does not confirm player identity')
        if club=='chelsea':
            match=re.search(r'data-component="ProfilePage" data-props="(.*?)"',rawdoc,re.S)
            data=json.loads(html_module.unescape(match.group(1)))
            image=data['header']['playerImage']['file']
            obj=image['urlObject']
            url=f"https://res.cloudinary.com/{obj['cloudName']}/image/upload/c_fit,h_900,w_600/v1/{obj['publicId']}"
        elif club=='wolves':
            match=re.search(r'https://www\.wolves\.co\.uk/media/[^/" ]+/'+re.escape(slug)+r'\.png',doc)
            if not match: raise ValueError('No player-specific official PNG portrait')
            url=match.group(0)+'?width=600'
        elif club=='spurs':
            match=re.search(r'https://static-files\.thfc\.pulselive\.com/players/[0-9]+x[0-9]+/'+ident+r'\.png',doc)
            if not match: raise ValueError('No source-ID-linked portrait in official profile JSON-LD')
            url=match.group(0)
        else:
            tags=re.findall(r'<img[^>]*>',doc)
            candidates=[]
            for tag in tags:
                alt=re.search(r'alt="([^"]*)"',tag)
                if not alt or not all(part in unicodedata.normalize('NFKD',alt.group(1)).encode('ascii','ignore').decode().lower() for part in slug.split('-')): continue
                src=re.search(r'src="([^"]+)"',tag)
                if src: candidates.append(src.group(1))
            if not candidates: raise ValueError('No identity-labelled portrait img in official profile')
            url=candidates[0]
            if url.startswith('/'):
                url='https://'+urlparse(profile).netloc+url
            if '/_next/image?' in url:
                url=parse_qs(urlparse(url).query)['url'][0]
        blob=read_public(url)
        with Image.open(io.BytesIO(blob)) as im:
            im.load(); width,height=im.size
            rgba=im.convert('RGBA')
            if min(width,height)<90 or not rgba.getbbox(): raise ValueError('Empty or too-small image')
            if im.format!='PNG':
                buff=io.BytesIO();rgba.save(buff,format='PNG');blob=buff.getvalue()
        relative=f'assets/media/real-heads/p{ident}.png'
        (WEB/relative).write_bytes(blob)
        row.update(status='downloaded',url=url,profile_url=profile,local_path=relative,sha256=hashlib.sha256(blob).hexdigest(),width=width,height=height,bytes=len(blob),evidence=row['evidence']+'; official club profile title and player-specific portrait',framing='Original club image; no local cropping applied')
        row.pop('errors',None)
    except Exception as error:
        attempts.append({'url':profile,'error':str(error)})
        row['errors']=[a['error'] for a in attempts]
    return row

def clubs_main():
    rows=json.loads(OUTPUT.read_text(encoding='utf-8')); assigned={r['id']:r for r in rows}
    jobs=[]
    for club, entries in CLUB_PROFILES.items():
        if '--last-profiles' in sys.argv and club not in ('palace','fulham'): continue
        if '--final-clubs' in sys.argv and club not in ('spurs','united_u18','united_u21'): continue
        for entry in entries:
            ident,slug=entry.split(':')
            if ident in assigned and assigned[ident]['status']!='downloaded': jobs.append((assigned[ident],club,slug))
    with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
        for row in pool.map(lambda args:club_fetch(*args),jobs):
            assigned[row['id']]=row
            OUTPUT.write_text(json.dumps(list(assigned.values()),ensure_ascii=False,indent=2),encoding='utf-8')
            print(row['id'],row['name'],row['status'],flush=True)
    validate_results()

def validate_results():
    rows=json.loads(OUTPUT.read_text(encoding='utf-8'))
    allowed={p['id'] for p in json.loads((AUDIT/'network-input.json').read_text(encoding='utf-8'))}
    assert len(rows)==len(allowed) and {r['id'] for r in rows}==allowed
    hashes={}
    for row in rows:
        if row['status']!='downloaded':
            row['errors']=[a['error'] for a in row.get('attempts',[])]
            continue
        blob=(WEB/row['local_path']).read_bytes()
        assert hashlib.sha256(blob).hexdigest()==row['sha256']
        with Image.open(io.BytesIO(blob)) as im:
            im.load(); rgba=im.convert('RGBA')
            assert im.format=='PNG' and min(im.size)>=90 and rgba.getbbox()
            row['width'],row['height']=im.size
            row['pixel_sha256']=hashlib.sha256(rgba.tobytes()).hexdigest()
            key=(im.size,row['pixel_sha256'])
            assert key not in hashes, f"Repeated decoded portrait: {hashes.get(key)} and {row['id']}"
            hashes[key]=row['id']
        row['validation']='Pillow decoded PNG; non-empty; SHA256 verified; unique decoded pixels across assignment'
    OUTPUT.write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({'assigned':len(rows),'downloaded':len(hashes),'unavailable':len(rows)-len(hashes),'unique_decoded_portraits':len(hashes)}),flush=True)

if __name__=='__main__':
    if '--verify' in sys.argv: validate_results()
    elif any(s in sys.argv for s in ('--clubs','--final-clubs','--last-profiles')): clubs_main()
    else: main()
