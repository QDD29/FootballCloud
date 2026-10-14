"""A-owned original portrait discovery, source and visual-review evidence."""
import concurrent.futures, hashlib, html, io, json, re, sys, urllib.request, unicodedata
import requests
from pathlib import Path
from urllib.parse import urljoin
from PIL import Image, ImageDraw
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/portraits_a'
OUT.mkdir(exist_ok=True); (OUT/'originals').mkdir(exist_ok=True); (OUT/'pages').mkdir(exist_ok=True)
TASKS=json.loads((OUT/'tasks.json').read_text(encoding='utf-8'))
def read(url):
    response=requests.get(url,headers={'User-Agent':'Mozilla/5.0','Referer':url},timeout=24)
    response.raise_for_status();return response.content
def slug(s):return re.sub('[^a-z0-9]+','-',unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode().lower()).strip('-')
def new(t):
    return dict(system_id=t['system_id'],name=t['name'],sourceIDs={'source_namespace':t['system_id'].split(':')[0],'source_id':t['source_id']},source_team_names=t['source_team_names'],date='2026-10-09',profile_url=None,image_url=None,local_original_path=None,format=None,size=None,sha256=None,identity_evidence=[],attribution=None,search_log=[],status='searching',next_path='Club academy/historical profile or captioned official news',visual_review='pending')
def save(rows): (OUT/'results.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
def rows():return json.loads((OUT/'results.json').read_text(encoding='utf-8')) if (OUT/'results.json').exists() else [new(t) for t in TASKS]
def image(r,url,profile,evidence,blob=None):
    if any(s in url.lower() for s in ['silhouette','placeholder','default-avatar','no-image','noimage']):raise ValueError('Placeholder prohibited')
    blob=read(url) if blob is None else blob
    im=Image.open(io.BytesIO(blob)); im.load()
    if min(im.size)<80:raise ValueError('Image under 80px')
    sha=hashlib.sha256(blob).hexdigest(); ext=im.format.lower().replace('jpeg','jpg')
    path=OUT/'originals'/(r['system_id'].replace(':','_')+'.'+ext); path.write_bytes(blob)
    r.update(profile_url=profile,image_url=url,local_original_path=str(path),format=im.format,size=list(im.size),bytes=len(blob),sha256=sha,status='pending_visual_review',identity_evidence=evidence,attribution='Copyright original club/league photographer; source retained for attribution; no redistribution license asserted')
def pl(r):
    if not r['system_id'].startswith('REAL:'):return r
    ident=r['sourceIDs']['source_id']; profile='https://www.premierleague.com/en/players/'+ident+'/'+slug(r['name'])+'/overview'
    try:
        page=read(profile).decode('utf-8');(OUT/'pages'/('pl-'+ident+'.html')).write_text(page,encoding='utf-8')
        if ('data-player-id="'+ident+'"') not in page:raise ValueError('Profile lacks requested exact source ID')
        urls=list(dict.fromkeys(re.findall(r'https://resources\.premierleague\.com/premierleague25/photos/players/[^"<>\s]*?/'+ident+r'\.png',page)))
        r['search_log'].append({'url':profile,'result':'Exact data-player-id verified','published_image_urls':urls})
        for u in urls:
            try:image(r,u,profile,['Official PL profile data-player-id='+ident,'Page describes '+r['name']+'; local PL/FPL rows preserve same source ID']);return r
            except Exception as e:r['search_log'].append({'url':u,'result':str(e)})
    except Exception as e:r['search_log'].append({'url':profile,'result':str(e)})
    return r
def contact():
    data=[r for r in rows() if r.get('local_original_path')]
    for offset in range(0,len(data),15):
        group=data[offset:offset+15]; sheet=Image.new('RGB',(1000,960),'#dde4eb');d=ImageDraw.Draw(sheet)
        for i,r in enumerate(group):
            im=Image.open(r['local_original_path']).convert('RGBA'); im.thumbnail((188,262))
            x=(i%5)*200+(200-im.width)//2;y=(i//5)*320+20;sheet.paste(im,(x,y),im)
            d.text(((i%5)*200+8,(i//5)*320+286),r['name'],fill='black');d.text(((i%5)*200+8,(i//5)*320+302),r['system_id'].split(':')[0]+':'+r['sourceIDs']['source_id'],fill='black')
        sheet.save(OUT/('contact-'+str(offset//15+1)+'.jpg'))
    print('Contacts',len(data),flush=True)
def alias(r):
    if r.get('local_original_path'):return r
    urls=[u for a in r['search_log'] for u in a.get('published_image_urls',[])]
    for u in urls:
        u=u.replace('resources.premierleague.com','resources.premierleague.pulselive.com')
        try:image(r,u,next(a['url'] for a in r['search_log'] if a.get('published_image_urls')),['Exact PL source ID '+r['sourceIDs']['source_id']+' verified in saved profile; published image hostname alias']);return r
        except Exception as e:r['search_log'].append({'url':u,'result':str(e)})
    return r
SPECS={
'Kaden Rodney':'https://www.cpfc.co.uk/teams/first-team/midfielder/kaden-rodney/',
'Callum Olusesi':'https://www.tottenhamhotspur.com/player/499726/callum-olusesi',
'Tom Edozie':'https://www.wolves.co.uk/news/mens-first-team/20260218-edozie-you-dream-of-moments-like-this/?isNative=true',
'Shumaira Mheuka':'https://www.chelseafc.com/en/teams/profile/shumaira-mheuka',
'Harry Howell':'https://www.brightonandhovealbion.com/pages/en/player-detail-statistics-midfielder/597320',
'Rio Cardines':'https://www.cpfc.co.uk/teams/first-team/rio-cardines/',
'Bradley Burrowes':'https://www.avfc.co.uk/players/u21/bradleyburrowes/',
'Nehemiah Oriola':'https://www.brightonandhovealbion.com/media-article/mft-mu21-nehemiah-oriola-new-contract-june-2026',
'James Rowswell':'https://www.tottenhamhotspur.com/player/499716/james-rowswell/biography',
'George Hemmings':'https://www.avfc.co.uk/news/2024/april/05/hemmings-signs-pro-contract/',
'Bendito Mantato':'https://www.manutd.com/en/teams/men-u19s/bendito-mantato',
'Alysson':'https://www.avfc.co.uk/news/2026/january/01/signing-who-is-alysson-/',
'Souza':'https://www.tottenhamhotspur.com/player/616221/-souza/overview',
'Jesse Derry':'https://www.chelseafc.com/en/teams/profile/jesse-derry',
'Isaac Hayden':'https://www.qpr.co.uk/news/2025/august/25/isaac-hayden-returns-to-qpr/',
'Jenson Jones':'https://www.uefa.com/uefaeuropaleague/clubs/players/250226100--jenson-jones/',
'Darko Churlinov':'https://schalke04.de/en/team/churlinov-returns-to-fc-schalke-04/',
'Reece Welch':'https://www.evertonfc.com/players/under-21/reecewelch',
'Boubacar Traoré':'https://www.wolves.co.uk/news/mens-first-team/20220901-gallery-traore-secures-deadline-day-loan-to-wolves/',
'Alfie Brooks':'https://telfordunited.com/news/2025/08/08/welcome-freddie-and-alfie',
'Ollie Shield':'https://www.brentfordfc.com/en/teams/profile/ollie-shield',
'Isaac Heath':'https://www.evertonfc.com/players/under-21/isaacheath',
'Josh Nichols':'https://www.arsenal.com/news/young-gun-josh-nichols-under-18',
'Harrison Dudziak':'https://www.arsenal.com/fixture/under-18/2024-Feb-17/southampton-u18-2-2-under-18-match-report',
'Jaden Dixon':'https://www.arsenal.com/academy/players/jaden-dixon',
'Jayden Danns':'https://www.liverpoolfc.com/teams/academy/jayden-danns',
'Danny Imray':'https://www.cpfc.co.uk/teams/first-team/defender/danny-imray/',
'Coby Ebere':'https://www.evertonfc.com/players/under-21/cobyebere',
'Alfie McNally':'https://www.fulhamfc.com/players/under-21s/alfie-mcnally/',
'Lino da Cruz Sousa':'https://www.avfc.co.uk/players/u21/linosousa/',
'Temple Ojinnaka':'https://www.wolves.co.uk/news/academy/20230202-ojinnaka-signs-professional-deal/',
'Michael Laffey':'https://www.liverpoolfc.com/teams/academy/michael-laffey',
'Charlie Gray':'https://www.mancity.com/news/mens/who-is-manchester-citys-charlie-gray-63901602',
'Ronnie Hollingshead':'https://www.avfc.co.uk/players/u21/ronniehollingshead/',
'Alfie Pond':'https://www.wolves.co.uk/teams/mens-first-team/alfie-pond/',
'Kian Noble':'https://www.mancity.com/news/eds-academy/kian-noble-pl2-pots-nominee-63913743',
'Keyrol Figueroa':'https://www.liverpoolfc.com/teams/academy/keyrol-figueroa',
'Zain Silcott-Duberry':'https://rochdaleafc.co.uk/zain-silcott-duberry/',
'Tommy Pilling':'https://www.liverpoolfc.com/teams/academy/tommy-pilling',
'Travis Patterson':'https://www.avfc.co.uk/players/u21/travispatterson/',
'Martin Sherif':'https://www.evertonfc.com/players/under-21/martinsherif',
'Aaron Bott':'https://www.nottinghamforest.co.uk/players/u21/aaronbott/',
'Justin Hanks':'https://www.nottinghamforest.co.uk/players/u21/justinhanks/',
'Kadan Young':'https://www.avfc.co.uk/players/u21/kadanyoung/',
'Jackson Izquierdo':'https://www.cpfc.co.uk/teams/under-21/jackson-izquierdo/',
'Riley Owen':'https://www.brentfordfc.com/en/teams/profile/riley-owen',
'Charlie Tasker':'https://rochdaleafc.co.uk/tasker-joins-on-loan/',
'Callum Bates':'https://www.evertonfc.com/players/under-21/callumbates',
'Dominic Sadi':'https://www.skysports.com/football/player/194968/dominic-sadi',
'Alexei Rojas':'https://www.arsenal.com/academy/players/alexei-rojas',
'Kaden Braithwaite':'https://www.mancity.com/news/mens/kaden-braithwaite-dad-black-history-month-63863294',
'Luka Bentt':'https://www.brentfordfc.com/en/teams/men-s-b-team/luka-bentt',
'Bastien Meupiyou Menadjou':'https://www.wolves.co.uk/teams/mens-first-team/bastien-meupiyou/',
'Luis Eduardo Soares da Silva':'https://www.nottinghamforest.co.uk/players/first-team/cuiabano/',
'Brayden Clarke':'https://www.arsenal.com/news/brayden-clarke-signs-professional-contract-aJeuB9T27LD0',
'Sam Proctor':'https://www.avfc.co.uk/players/u21/samproctor/',
'Garang Kuol':'https://www.chanceliga.cz/hrac/4967-garang-kuol',
'Stephen Mfuni':'https://www.mancity.com/news/mens/who-is-stephen-mfuni-1-63903658',
'Brandon Pouani':'https://www.burnleyfootballclub.com/player-profile/566214',
'Joe Knight':'https://www.brightonandhovealbion.com/player-detail-statistics-midfielder/567121',
'Archie Whitehall':'https://www.nottinghamforest.co.uk/players/u21/archiewhitehall/',
'Callan McKenna':'https://queensparkfc.co.uk/callan-mckenna-heads-to-afc-bournemouth/',
'Triston Rowe':'https://www.uefa.com/uefasupercup/clubs/players/250170121--triston-rowe/',
'Jack Whittaker':'https://sportsbyte.sunderland.ac.uk/2026/04/18/hes-a-wonderful-technical-player-murty-praises-whittaker-performance/',
'Jaydon Jones':'https://www.uefa.com/uefaeuropaleague/clubs/players/250226102--jaydon-jones/',
'Keehan Willows':'https://www.nottinghamforest.co.uk/players/u21/keehanwillows/',
}
def club(r):
    profile=SPECS.get(r['name'])
    if not profile or r.get('local_original_path'):return r
    try:
        raw=read(profile).decode('utf-8'); page=html.unescape(raw).replace('\\/','/')
        (OUT/'pages'/('club-'+slug(r['name'])+'.html')).write_text(raw,encoding='utf-8')
        title=re.search(r'<title[^>]*>(.*?)</title>',page,re.S);title=html.unescape(title.group(1)) if title else ''
        common={'Lino da Cruz Sousa':'Lino Sousa','Bastien Meupiyou Menadjou':'Bastien Meupiyou','Luis Eduardo Soares da Silva':'Cuiabano'}.get(r['name'],r['name'])
        if slug(common).replace('-','') not in slug(title).replace('-','') and common.lower() not in page.lower():raise ValueError('No requested player name in page')
        candidates=[]; named=[]
        for tag in re.findall(r'<img[^>]+>',page):
            alt=re.search(r'alt=[\"\']([^\"\']*)',tag);src=re.search(r'(?:src|data-src)=[\"\']([^\"\']*)',tag)
            if alt and src and all(w in slug(alt.group(1)) for w in slug(r['name']).split('-')):named.append(urljoin(profile,src.group(1)))
        words=slug(common).split('-')
        for u in re.findall(r'https?://[^"<>\s\\]+',page):
            if ('.png' in u or '.jpg' in u or '.jpeg' in u or '.webp' in u) and all(w in slug(u) for w in words):candidates.append(u)
        if 'chelseafc' in profile:
            m=re.search(r'data-component="ProfilePage" data-props="(.*?)"',raw,re.S)
            if m:
                data=json.loads(html.unescape(m.group(1)));obj=data['header']['playerImage']['file']['urlObject'];named.insert(0,f"https://res.cloudinary.com/{obj['cloudName']}/image/upload/v1/{obj['publicId']}")
        if 'tottenhamhotspur' in profile:
            ident=profile.split('/player/')[1].split('/')[0]; named=re.findall(r'https://static-files\.thfc\.pulselive\.com/players/[0-9]+x[0-9]+/'+ident+r'\.png',page)+named
        if not named and not candidates:
            # An article's lead image is a candidate only; source/visual review must identify the person.
            metas=re.findall(r'<meta[^>]+>',page)
            for tag in metas:
                if re.search(r'(?:property|name)=[\"\']og:image[\"\']',tag):
                    m=re.search(r'content=[\"\']([^\"\']+)',tag)
                    if m:candidates.append(html.unescape(m.group(1)))
        if 'fulhamfc' in profile:
            candidates=re.findall(r'https://images\.webapi\.fulhamfc\.com/fit-in/600x600/[^"<> ]+',page)+candidates
        urls=list(dict.fromkeys(named+candidates));r['search_log'].append({'url':profile,'result':'Name present on official page','title':title,'candidate_urls':urls})
        for u in urls[:4]:
            try:image(r,u,profile,['Official page title: '+title,'Requested name and source team '+','.join(r['source_team_names'])+'; PL source ID '+r['sourceIDs']['source_id']+' local record','Image alt/name binding' if u in named else 'Lead image on named official article/profile; pending visual identity review']);return r
            except Exception as e:r['search_log'].append({'url':u,'result':str(e)})
    except Exception as e:r['search_log'].append({'url':profile,'result':str(e)})
    return r
if __name__=='__main__':
    if '--contact' in sys.argv:contact()
    else:
        data=rows(); output=[]
        with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
            for r in pool.map(club if '--club' in sys.argv else alias if '--alias' in sys.argv else pl,data):
                output.append(r);save(output+data[len(output):])
                if len(output)%15==0:print(len(output),sum(bool(r['local_original_path']) for r in output),flush=True)
        save(output)
