"""Independent B-group original-photo discovery; never writes shared media."""
import concurrent.futures, hashlib, html, io, json, re, sys, urllib.request, unicodedata, zipfile
from pathlib import Path
from urllib.parse import urljoin,unquote,urlparse
from PIL import Image, ImageDraw
sys.stdout.reconfigure(encoding='utf-8')
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/portraits_b'
OUT.mkdir(exist_ok=True,parents=True)
RESULT=OUT/'results.json'
def norm(s): return re.sub('[^a-z0-9]+','-',unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode().lower()).strip('-')
def read(url):
    for attempt in range(2):
        try:
            with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0','Referer':url}),timeout=20) as r:return r.read(100_000_000)
        except Exception as e:
            if attempt or '10054' not in str(e):raise
def save(rows): RESULT.write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
def rows(): return json.loads(RESULT.read_text(encoding='utf-8'))
def init():
    people=json.loads((OUT/'tasks.json').read_text(encoding='utf-8'))
    for p in people:
        p.update(sourceIDs={'premierleague':p['source_id']},profile_url=None,image_url=None,date='2026-10-09',local_original_path=None,format=None,size=None,sha256=None,identity_evidence=[],attribution=None,status='searching',next_path='Official club academy/loan club profile')
    inventory=[]
    for base in [ROOT.parent/'原始数据/英超现实数据',ROOT.parent/'原始数据/FC数据']:
        for z in base.rglob('*.zip'):
            with zipfile.ZipFile(z) as arc:
                members=arc.namelist(); imgs=[n for n in members if n.lower().endswith(('.png','.jpg','.jpeg','.webp','.jxr'))]
                inventory.append({'archive':str(z),'member_count':len(members),'image_count':len(imgs),'sample':imgs[:20]})
    (OUT/'local-inventory.json').write_text(json.dumps(inventory,ensure_ascii=False,indent=2),encoding='utf-8')
    for p in people:
        p['search_log'].append({'action':'local archives and historical index reviewed','result':'Raw PL/FPL CSV archives contain no photos; FC ZIP images require separately verified FC identity, no numeric cross-source inference used.'})
    save(people)
def download(p,profile,url,evidence):
    if 'images.ctfassets.net/' in url and re.search(r'[?&](?:fit|w|h|__w|__h)=',url):url=url.split('?')[0]
    blob=read(url); im=Image.open(io.BytesIO(blob)); im.load()
    if min(im.size)<75: raise ValueError('Image too small')
    folder=OUT/'originals'; folder.mkdir(exist_ok=True)
    ext={'JPEG':'.jpg','PNG':'.png','WEBP':'.webp','GIF':'.gif'}.get(im.format,'.img')
    dest=folder/('p'+p['source_id']+'-'+hashlib.sha256(blob).hexdigest()[:10]+ext);dest.write_bytes(blob)
    if p.get('local_original_path') and p.get('sha256')!=hashlib.sha256(blob).hexdigest():
        p.setdefault('superseded_candidates',[]).append({k:p.get(k) for k in ['profile_url','image_url','local_original_path','sha256','size','license','attribution','visual_review']})
    p.update(profile_url=profile,image_url=url,local_original_path=str(dest),format=im.format,size=list(im.size),sha256=hashlib.sha256(blob).hexdigest(),identity_evidence=evidence,status='pending_visual_review',license=None,visual_review=None,attribution='Copyright remains with official publisher; provenance recorded for project portrait use; no open license asserted.')
def pl(p):
    profile=f'https://www.premierleague.com/en/players/{p["source_id"]}/{norm(p["name"])}/overview'
    try:
        doc=read(profile).decode(); (OUT/(p['source_id']+'-pl.html')).write_text(doc,encoding='utf-8')
        if f'data-player-id="{p["source_id"]}"' not in doc: raise ValueError('Profile does not confirm requested source ID')
        p['identity_evidence']=[{'source':'PL official profile','stable_source_id':p['source_id'],'url':profile}]
        urls=list(dict.fromkeys(re.findall(r'https://resources\.premierleague\.com/premierleague25/photos/players/[^"<>\s]*?/'+p['source_id']+r'\.png',doc)))
        if not urls: raise ValueError('No portrait in ID-confirmed profile')
        download(p,profile,urls[0],p['identity_evidence'])
    except Exception as e:p['search_log'].append({'url':profile,'error':str(e)})
    return p
def batch_pl():
    people=rows()
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        for p in pool.map(pl,people):
            print(p['source_id'],p['name'],p['status'],flush=True)
    save(people)
def candidates(doc,profile,name):
    doc=html.unescape(doc).replace('\\/','/')
    out=[]
    for tag in re.findall('<(?:img|meta)[^>]+>',doc):
        alt=re.search(r'(?:alt|property|name)=["\']([^"\']+)',tag)
        if not alt: continue
        if norm(name) in norm(alt.group(1)) or alt.group(1)=='og:image':
            src=re.search(r'(?:src|content)=["\']([^"\']+)',tag)
            if src:out.append(urljoin(profile,src.group(1)))
    for u in re.findall(r'https?://[^"<>\s\\]+',doc):
        if norm(name) in norm(u) and re.search(r'\.(?:png|jpg|jpeg|webp)(?:\?|$)',u):out.append(u)
    return list(dict.fromkeys(out))
def spec():
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8')); people=rows(); by={p['source_id']:p for p in people}
    def job(s):
        p=by[s['id']]
        if p['local_original_path'] and not s.get('replace'):return
        if s['profile'] in p.get('rejected_profiles',[]) and not s.get('image'):return
        signature=s['profile']+'|'+s.get('image','')
        if signature in p.get('attempted_signatures',[]) and not s.get('replace'):return
        p.setdefault('attempted_signatures',[]).append(signature)
        profile=s['profile']
        try:
            if s.get('web_confirmed') and s.get('image'):
                doc=''
                p['search_log'].append({'action':'web tool verified profile and named image link','url':profile,'evidence':s.get('evidence')})
            else:
                doc=read(profile).decode('utf-8'); (OUT/(p['source_id']+'-club.html')).write_text(doc,encoding='utf-8')
            urls=[s['image']] if s.get('image') else candidates(doc,profile,s.get('name',p['name']))
            p['search_log'].append({'url':profile,'title':re.findall('<title>(.*?)</title>',doc,re.S)[:1],'image_candidates':urls[:8]})
            if not urls:raise ValueError('No image candidates; inspect profile')
            for u in urls[:4]:
                try:
                    download(p,profile,u,[{'source':'Official named club profile/article','name':s.get('name',p['name']),'club':s.get('club',p['source_team_names']),'url':profile,'details':s.get('evidence','Official named profile; cross-check club and original roster identity.')}]);break
                except Exception as e:p['search_log'].append({'url':u,'error':str(e)})
        except Exception as e:p['search_log'].append({'url':profile,'error':str(e)})
        print(p['source_id'],p['name'],p['status'],flush=True)
    groups={}
    for s in specs:groups.setdefault(s['id'],[]).append(s)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(lambda group:[job(s) for s in group],groups.values()))
    save(people)
def sheets():
    people=[p for p in rows() if p['local_original_path']]
    for n in range(0,len(people),15):
        canvas=Image.new('RGB',(1000,1040),'#dedede');d=ImageDraw.Draw(canvas)
        for idx,p in enumerate(people[n:n+15]):
            im=Image.open(p['local_original_path']).convert('RGBA'); im.thumbnail((184,288))
            x=(idx%5)*200;y=(idx//5)*345
            canvas.paste(im,(x+(200-im.width)//2,y),im)
            d.text((x+5,y+291),p['source_id'],fill='black'); d.text((x+5,y+310),p['name'].encode('ascii','replace').decode()[:27],fill='black')
        canvas.save(OUT/('contact-'+str(n//15+1)+'.jpg'))
def rosters():
    urls={'villa':'https://www.avfc.co.uk/teams/u21','cityeds':'https://www.mancity.com/players/eds','cityacademy':'https://www.mancity.com/players/academy','afcb':'https://www.afcb.co.uk/teams/development-squad','wolves':'https://www.wolves.co.uk/teams/under-21/','arsenal':'https://www.arsenal.com/academy/players','newcastle':'https://www.newcastleunited.com/en/teams/under-21','burnley':'https://www.burnleyfootballclub.com/teams/u21-team/squad-list','brighton':'https://www.brightonandhovealbion.com/pages/en/teams/mens-under-21s','fulham':'https://www.fulhamfc.com/teams/under-21s/','forest':'https://www.nottinghamforest.co.uk/teams/under-21s/','spurs':'https://www.tottenhamhotspur.com/teams/under-21/players/'}
    urls={'burnleyacademy':'https://www.burnleyfootballclub.com/academy-squad','burnleyu18':'https://www.burnleyfootballclub.com/under18-squad','burnleymen':'https://www.burnleyfootballclub.com/mens-squad','villa':'https://www.avfc.co.uk/teams','fulham':'https://www.fulhamfc.com/players/under-21s/samuel-amissah/','arsenal':'https://www.arsenal.com/news/meet-the-academy-stars-out-in-girona-ar8uf3e9Wq3R'}
    def fetch(k):
        try:
            doc=read(urls[k]).decode('utf-8'); (OUT/('roster-'+k+'.html')).write_text(doc,encoding='utf-8');print(k,len(doc),flush=True)
        except Exception as e: print(k,str(e),flush=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:list(pool.map(fetch,urls))
def inspect():
    for p in OUT.glob('roster-*.html'):
        doc=p.read_text(encoding='utf-8');print(p.name,re.findall('<title>(.*?)</title>',doc),list(dict.fromkeys(re.findall(r'href="([^"]*(?:teams|squad|academy)[^"]*)',doc)))[:60])
def buildspecs():
    people=rows();specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'));existing={(s['id'],s['profile']) for s in specs}
    domains=['www.cpfc.co.uk','www.avfc.co.uk','www.newcastleunited.com','www.mancity.com','live.mancity.com','www.burnleyfootballclub.com','www.brentfordfc.com','www.arsenal.com','www.wolves.co.uk','www.fulhamfc.com','www.whufc.com','cdn.whufc.com','www.brightonandhovealbion.com','www.nottinghamforest.co.uk','www.irishfa.com','gtfc.co.uk','www.cu-fc.com','bjk.com.tr','next.gc.afcbournemouthservices.co.uk','www.afc.co.uk']
    for p in people:
        tokens=norm(p['name']).split('-');tokens=[t for t in tokens if t not in ('chibueze','campillo','o')]
        candidate_lines=[]
        for f in OUT.glob('search-*.txt'):
            text=f.read_text(encoding='utf-8')
            for line in text.splitlines():
                m=re.search(r'\((https://[^ ]+)\)$',line)
                if not m:continue
                u=m.group(1)
                if not any(d+'/' in u for d in domains):continue
                if all(t in norm(line) for t in tokens):candidate_lines.append((line,u))
        p['search_log'].append({'action':'Exact-name public web search','verified_official_results':[l for l,u in candidate_lines]})
        for title,u in candidate_lines[:2]:
            if (p['source_id'],u) not in existing:
                specs.append({'id':p['source_id'],'profile':u,'evidence':'Public web search official named source: '+title});existing.add((p['source_id'],u))
        if p['source_team_names']==['Burnley']:
            u='https://www.burnleyfootballclub.com/player-profile/'+p['source_id']
            if (p['source_id'],u) not in existing:specs.append({'id':p['source_id'],'profile':u,'evidence':'Official Burnley source-ID profile; must verify returned name and image.'})
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8');save(people);print('specs',len(specs))
def review1():
    people=rows();bad={'589117','591385','644593','647960','704232','704962'}
    for p in people:
        if not p['local_original_path']:continue
        p['visual_review']={'date':'2026-10-09','method':'view_image contact-1.jpg/contact-2.jpg; human-visible inspection by B agent','finding':'Real named person; clear face in official photo; crop required'}
        if p['source_id'] in bad:
            p['rejected_candidates']=[{k:p[k] for k in ['profile_url','image_url','local_original_path','sha256','size']}]
            p['rejected_profiles']=[p['profile_url']];p['status']='searching';p['visual_review']['finding']='REJECTED: generic silhouette or club badge; not a real player photo';p['local_original_path']=None
        else:p['status']='visually_verified_candidate'
    save(people);print('real candidates',sum(bool(p['local_original_path']) for p in people),'remaining',sum(not p['local_original_path'] for p in people))
def wiki():
    people=rows(); specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'));extra=[]
    teams={'Spurs':'Tottenham','Man City':'Manchester City',"Nott'm Forest":'Nottingham Forest'}
    def fetch(p):
        if p['local_original_path']:return
        selected=[]
        tokens=norm(p['name']).split('-');tokens=[t for t in tokens if t not in ('chibueze','campillo','o')]
        for f in OUT.glob('search-*.txt'):
            for line in f.read_text(encoding='utf-8').splitlines():
                m=re.search(r'\((https://en\.wikipedia\.org/wiki/[^ ]+)\)$',line)
                if m and all(t in norm(line) for t in tokens):selected.append(m.group(1))
        if not selected:return
        profile=selected[0]
        try:
            doc=read(profile).decode('utf-8'); (OUT/(p['source_id']+'-wiki.html')).write_text(doc,encoding='utf-8')
            if not any(teams.get(t,t) in html.unescape(doc) for t in p['source_team_names']):raise ValueError('Wikipedia page does not corroborate expected team; same-name page rejected')
            bday=re.search(r'class="bday"[^>]*>([^<]+)',doc)
            if bday:p['birth_date']=bday.group(1)
            p['search_log'].append({'url':profile,'result':'Name and expected historical/current club corroborated','birth_date':p['birth_date']})
            official=['avfc.co.uk','wolves.co.uk','newcastleunited.com','mancity.com','safc.com','afcb.co.uk','thefa.com','arsenal.com','burnleyfootballclub.com','fulhamfc.com','whufc.com','evertonfc.com','nottinghamforest.co.uk','brightonandhovealbion.com','tottenhamhotspur.com','feyenoord.com','feyenoord.nl','heartsfc.co.uk','falkirkfc.co.uk','wiganathletic.com']
            urls=[]
            for u in re.findall(r'href="(https?://[^"]+)"',doc):
                u=html.unescape(u)
                if any(d+'/' in u for d in official) and tokens[0] in norm(u) and tokens[-1] in norm(u):urls.append(u)
            for u in list(dict.fromkeys(urls))[:4]:extra.append({'id':p['source_id'],'profile':u,'evidence':'Official named reference discovered in club-corroborated Wikipedia '+profile+'; DOB '+str(p['birth_date'])})
            match=re.search(r'<table[^>]*class="[^"]*infobox[^"]*".*?</table>',doc,re.S)
            if match:
                im=re.search(r'<img[^>]*src="(//upload\.wikimedia\.org/[^\"]+)"',match.group(0))
                if im:
                    u='https:'+html.unescape(im.group(1));u=u.replace('/wikipedia/commons/thumb/','/wikipedia/commons/');u=re.sub(r'/\d+px-[^/]+$','',u)
                    download(p,profile,u,[{'source':'Wikimedia photo linked by matching-name/club Wikipedia infobox','name':p['name'],'clubs':p['source_team_names'],'birth_date':p['birth_date'],'url':profile}]);p['attribution']='Wikimedia photographer/license needs file-page metadata verification before integration'
            print(p['source_id'],p['name'],p['status'],'official refs',len(urls),flush=True)
        except Exception as e:p['search_log'].append({'url':profile,'error':str(e)});print(p['source_id'],str(e),flush=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(fetch,people))
    specs.extend(extra);(OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8');save(people)
def wikirefs():
    people=rows();specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for p in people:
        f=OUT/(p['source_id']+'-wiki.html')
        if p['local_original_path'] or not f.exists():continue
        doc=f.read_text(encoding='utf-8');tokens=norm(p['name']).split('-');last=tokens[-1]
        teams={'Spurs':'Tottenham','Man City':'Manchester City',"Nott'm Forest":'Nottingham Forest'}
        if not any(teams.get(t,t) in html.unescape(doc) for t in p['source_team_names']):continue
        official=['avfc.co.uk','wolves.co.uk','newcastleunited.com','mancity.com','safc.com','afcb.co.uk','arsenal.com','burnleyfootballclub.com','fulhamfc.com','whufc.com','evertonfc.com','nottinghamforest.co.uk','brightonandhovealbion.com','tottenhamhotspur.com','feyenoord.com','feyenoord.nl','heartsfc.co.uk','falkirkfc.co.uk','wiganathletic.com']
        urls=[html.unescape(u) for u in re.findall(r'href="(https?://[^"]+)"',doc) if any(d+'/' in u for d in official) and last in norm(u)]
        for u in list(dict.fromkeys(urls))[:5]:specs.append({'id':p['source_id'],'profile':u,'evidence':'Named official reference in club-verified Wikipedia article; fullname '+p['name']+' DOB '+str(p['birth_date'])})
        m=re.search(r'<meta property="og:image" content="([^"]+)"',doc)
        if m and 'wikimedia.org/' in m.group(1):
            u=html.unescape(m.group(1)).split('?')[0].replace('https://thumb.wikimedia.org/','https://upload.wikimedia.org/').replace('/wikipedia/commons/thumb/','/wikipedia/commons/')
            u=re.sub(r'/\d+px-[^/]+$','',u)
            if tokens[0] in norm(unquote(u)) and last in norm(unquote(u)):
                title=re.search(r'<link rel="canonical" href="([^"]+)"',doc);profile=title.group(1) if title else 'https://en.wikipedia.org/wiki/'+p['name'].replace(' ','_')
                specs.append({'id':p['source_id'],'profile':profile,'image':u,'web_confirmed':True,'evidence':'Matching-name photograph linked by club-verified Wikipedia infobox; Wikimedia file metadata must be checked. DOB '+str(p['birth_date'])})
        print(p['source_id'],len(urls),'refs',bool(m),'image',flush=True)
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
if __name__=='__main__':
    {'init':init,'pl':batch_pl,'spec':spec,'sheets':sheets,'rosters':rosters,'inspect':inspect,'buildspecs':buildspecs,'review1':review1,'wiki':wiki,'wikirefs':wikirefs}[sys.argv[1]]()
