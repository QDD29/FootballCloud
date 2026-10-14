import sys,json,re,html
from pathlib import Path
sys.stdout.reconfigure(encoding='utf-8')
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/portraits_b'
sys.path.insert(0,str(ROOT/'tools'))
import portraits_b_20261009 as b
if sys.argv[1]=='add':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for i,slug in [('608028','khari-ranson'),('616059','jack-porter'),('616068','ife-ibrahim'),('645551','ceadach-oneill')]:
        specs.append({'id':i,'profile':'https://www.arsenal.com/academy/players/'+slug,'evidence':'Official named Arsenal academy profile, existing named roster and exact name confirmed by public web search. Inspect response to verify canonical profile and image.'})
    specs.append({'id':'596054','profile':'https://xyzacademy.co.uk/tom-edozie-signs-scholarship-with-wolverhampton-wanderers-fc/','evidence':'Official XYZ academy signed Tom/Thomas Edozie to Wolves scholarship on 2022-09-27; same Wolverhampton player born2006-05-18 as public PL roster. Not Samuel Edozie brother.'})
    specs.append({'id':'596054','profile':'https://www.wolves.co.uk/news/academy/20240814-edozie-pens-first-professional-contract/','evidence':'Official Tom Edozie professional contract, 2024-08-14.'})
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='add-next':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    add=[('580921','https://www.mancity.com/news/mens/who-is-reigan-heskey-63894342','Reigan Heskey Manchester City, born2008-01-18, official debut story'),('580921','https://www.bundesliga.com/en/player/reigan-heskey/','Official current Cologne profile with same DOB2008-01-18; City departure confirmed'),('613232','https://www.scottishfa.co.uk/en/teams/mens-team/james-wilson','James Wilson official Scotland DOB2007-03-06, Hearts/Tottenham loan history; not older James'),('577731','https://www.lequipe.fr/Football/FootballFicheJoueur112213.html','Ben Broggio current Falkirk, DOB2007-01-29SuttonColdfield, source Arsenal Villa youth record corroborated'),('580919','https://www.mancity.com/players/tyrone-samba','Tyrone Prosper William Samba official City profile DOB2007-12-31; not fatherChristopher or brotherFloyd')]
    specs.extend({'id':sid,'profile':url,'evidence':e} for sid,url,e in add)
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='add-batch3':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    add=[('577731','https://falkirkfc.co.uk/ben-broggio-joins-on-loan/','Official Falkirk Ben Broggio Aston Villa loan announced Jan2026, 19-year-old England youth professional.'),('595480','https://www.mancity.com/news/eds-academy/man-city-academy-players-sign-scholarships-202526-63890179','Official named gallery FLOYD SAMBA caption, currentCitymidfielder, brotherTyrone; select image directly under exact caption, no groupheader.'),('595480','https://www.mancity.com/news/mens/who-is-city-s-floyd-samba-63925262','Official City senior debut profile FloydSamba,17England,notbrotherTyrone'),('617719','https://www.liverpoolfc.com/news/kornel-misciur-signs-first-professional-contract-lfc','Official KornelMisciur contract22Oct2024,17PolishEnglandGK,fromHull2023'),('579075','https://www.cpfc.co.uk/teams/first-team/asher-agbinone/','Official named first-teamprofileAsherAgbinone')]
    specs.extend({'id':sid,'profile':url,'evidence':e,'replace':sid in ['617719','579075']} for sid,url,e in add)
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='add-batch4':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    add=[{'id':'591385','profile':'https://www.fulhamfc.com/players/under-21s/samuel-amissah/','image':'https://images.webapi.fulhamfc.com/fit-in/1200x1200/4e94dcd0-97cb-11f1-b8aa-c9e6af2d15e3.jpg','web_confirmed':True,'evidence':'Exact named img alt SamuelAmissah player-bio image from cached officialprofile; official name Samuel Kweku Sarsah Amissah DOB2007-03-07 England and Fulham,playerIDc0f6b680-4511-11f0-a7d5-23eecacfc7ca','replace':True},
    {'id':'595480','profile':'https://www.mancity.com/news/eds-academy/man-city-academy-players-sign-scholarships-202526-63890179','image':'https://www.mancity.com/meta/media/mvvhdhge/floyd-samba-scholar.jpg?width=976','web_confirmed':True,'evidence':'Exact public named gallery caption FLOYD SAMBA linked image28; officialCity scholarship2025/26,notbrotherTyrone'},
    {'id':'611926','profile':'https://www.liverpoolfc.com/news/meet-academy-amara-nallos-love-defending-leadership-and-van-dijk-studies','evidence':'Official standalone interview namedAmaraNallo,18EnglandCB joinedWestHam2023','replace':True},
    {'id':'589121','profile':'https://www.alloaathletic.co.uk/2024/02/01/sutherland-from-saints/','evidence':'OfficialAlloaStMirrenEthanSutherland17yearold loan2024-02-01,subsequentWolveshistorycorroborated'},
    {'id':'590760','profile':'https://nk-rijeka.hr/daniel-adu-adjei-novi-igrac-hnk-rijeka/','evidence':'OfficialRijekaDanielAduAdjei signingAug2025,English2005-06-21,fromBournemouth'},
    {'id':'580921','profile':'https://www.mancity.com/news/mens/who-is-reigan-heskey-63894342','image':'https://www.mancity.com/meta/media/bc1hrnf5/reigan-heskey-united.jpg?width=1620','web_confirmed':True,'evidence':'OfficialReiganHeskeyCitydebutstorynamedimage19,notJadenHeskey'}]
    specs.extend(add)
    # Replace specs should run once, never overwrite a later reviewed photo with old candidates.
    for s in specs:
        if s.get('replace') and s['id'] in ['577722','579075','617719']:s.pop('replace')
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='inspect':
    for sid in sys.argv[2:]:
        f=OUT/(sid+'-club.html');doc=f.read_text(encoding='utf-8') if f.exists() else ''
        print(sid,'SIZE',len(doc),'TITLE',re.findall('<title>(.*?)</title>',doc))
        if len(doc)<10000:print(doc[:2000])
        else:
            us=re.findall(r'https?://[^"<>\s\\]+',html.unescape(doc).replace('\\/','/'))
            print(list(dict.fromkeys([u for u in us if re.search(r'\.(jpg|png|webp)',u)]))[:40])
            if sid in ['645618','577731']:
                for term in ['Burrowes','Broggio','cloudinary','imageUrl','headshot','__NUXT__','redmond','images.ctf','sanity']:
                    j=doc.lower().find(term.lower());print(term,j,doc[max(0,j-200):j+600])
elif sys.argv[1]=='contexts':
    for sid,term in [('591385','Amissah'),('589117','back left'),('590040','Sinclair'),('617719','kornel-misciur-contract')]:
        doc=(OUT/(sid+'-club.html')).read_text(encoding='utf-8')
        for m in list(re.finditer(term,doc,re.I))[:12]: print(sid,m.start(),doc[max(0,m.start()-250):m.start()+600])
elif sys.argv[1]=='commons':
    from urllib.parse import urlencode
    for sid,title in [('645618','Bradley Burrowes 28012025 (1).jpg'),('590035','Yusuf Akhamrich 02082026 (3).jpg'),('576756','Zepiqueno Redmond (cropped).jpg'),('618027','TJ Carroll 28102025 (1).jpg')]:
        url='https://commons.wikimedia.org/w/api.php?'+urlencode({'action':'query','format':'json','titles':'File:'+title,'prop':'imageinfo','iiprop':'url|extmetadata'})
        try:
            doc=b.read(url).decode('utf-8');(OUT/(sid+'-commons.json')).write_text(doc,encoding='utf-8');data=json.loads(doc);print(sid,json.dumps(data,ensure_ascii=False)[:6000],flush=True)
        except Exception as e:print(sid,str(e),flush=True)
elif sys.argv[1]=='download-common':
    people=b.rows();by={p['source_id']:p for p in people}
    for sid in ['645618','618027','590035','576756']:
        f=OUT/(sid+'-commons.json')
        if not f.exists():continue
        pages=json.loads(f.read_text(encoding='utf-8'))['query']['pages']
        for data in pages.values():
            infos=data.get('imageinfo',[])
            if not infos:continue
            info=infos[0];meta=info['extmetadata'];p=by[sid]
            try:
                if not p.get('local_original_path'):b.download(p,info['descriptionurl'],info['url'],[{'source':'Wikimedia Commons named photograph original caption','name':p['name'],'club':p['source_team_names'],'details':meta.get('ImageDescription',{}).get('value'),'file_page_id':data['pageid'],'url':info['descriptionurl']}])
                p['license']={'name':meta.get('LicenseShortName',{}).get('value'),'url':meta.get('LicenseUrl',{}).get('value'),'author':re.sub('<[^>]*>','',html.unescape(meta.get('Artist',{}).get('value',''))),'file_page':info['descriptionurl']}
                p['attribution']=str(p['license']);p['search_log'].append({'action':'Commons imageinfo metadata saved','path':str(f),'caption':meta.get('ImageDescription',{}).get('value')})
                print(sid,p['status'],flush=True)
            except Exception as e:print(sid,str(e),flush=True)
    b.save(people)
elif sys.argv[1]=='carter':
    people=b.rows();p=next(p for p in people if p['source_id']=='577722')
    u='https://images.ctfassets.net/rm6ms1yxue4m/3xZpqMWQfJlQheLnxmr9NO/3c491675374841d00fc3a5a72196850f/carter-pinnington-liverpool-fc-271025__282_29_3cd23b6e3065ade4521bfa7fdf0553fc.jpg'
    blob=b.read(u);from PIL import Image;import io,hashlib
    im=Image.open(io.BytesIO(blob));im.load();f=OUT/'originals'/('carter-better-'+hashlib.sha256(blob).hexdigest()[:10]+'.jpg');f.write_bytes(blob);print(str(f),im.size)
elif sys.argv[1]=='arsenal-full':
    people=b.rows()
    for p in people:
        if p['source_id'] not in ['588796','616074','616059','616068']:continue
        doc=(OUT/(p['source_id']+'-club.html')).read_text(encoding='utf-8')
        us=list(dict.fromkeys(re.findall(r'https://assets.arsenal.com/prod/images/portrait_1080_1920/[^"<>\s\\]+',html.unescape(doc))))
        try:
            if not us:raise ValueError('No observed full portrait variant')
            previous={k:p.get(k) for k in ['image_url','local_original_path','sha256','size']};p.setdefault('superseded_candidates',[]).append(previous)
            b.download(p,p['profile_url'],us[0],p['identity_evidence']);print(p['source_id'],p['local_original_path'],p['size'],flush=True)
        except Exception as e:print(p['source_id'],str(e),flush=True)
    b.save(people)
elif sys.argv[1]=='alternates':
    from PIL import Image
    import io,hashlib
    by={p['source_id']:p for p in b.rows()}
    urls=[(sid,by[sid]['image_url'].split('?')[0]) for sid in ['643473','579075','613232']]
    urls += [('579075','https://media-cdn.incrowdsports.com/47aba0ed-43f5-42f8-b042-50bef0c58bfa.jpg'),('580921','https://www.mancity.com/meta/media/bc1hrnf5/reigan-heskey-united.jpg?width=1620')]
    result=[]
    for sid,u in urls:
        try:
            blob=b.read(u);im=Image.open(io.BytesIO(blob));im.load();ext='.png' if im.format=='PNG' else '.jpg';f=OUT/'originals'/('alternate-'+sid+'-'+hashlib.sha256(blob).hexdigest()[:10]+ext);f.write_bytes(blob);result.append({'id':sid,'image':u,'path':str(f),'size':list(im.size),'sha256':hashlib.sha256(blob).hexdigest(),'format':im.format});print(sid,str(f),im.size,flush=True)
        except Exception as e:print(sid,str(e),flush=True)
    (OUT/'alternates.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='repair-reviewed':
    people=b.rows();alt=json.loads((OUT/'alternates.json').read_text(encoding='utf-8'))
    for p in people:
        if p['source_id']=='613232':
            a=next(a for a in alt if a['id']=='613232');p.update(image_url=a['image'],local_original_path=a['path'],size=a['size'],sha256=a['sha256'],format=a['format'],status='pending_visual_review')
            p['birth_date']='2007-03-06';p['nationality']='Scotland'
        if p['source_id']=='579075':
            a=next(a for a in alt if a['image'].endswith('47aba0ed-43f5-42f8-b042-50bef0c58bfa.jpg'));p.update(image_url=a['image'],local_original_path=a['path'],size=a['size'],sha256=a['sha256'],format=a['format'],status='pending_visual_review')
            p['identity_evidence'].append({'source':'Official AsherAgbinone MyStory article inline photograph','url':p['profile_url'],'details':'Article direct inline photo47aba; main foregroundplayer Palace yellow kit25, Arsenal red opposition excluded. Full original manually viewed.'})
        if p['source_id'] in ['617719','643473']:
            try:b.download(p,p['profile_url'],p['image_url'].split('?')[0],p['identity_evidence']);print(p['source_id'],p['local_original_path'],p['size'],flush=True)
            except Exception as e:print(p['source_id'],str(e),flush=True)
    b.save(people)
elif sys.argv[1]=='append-current':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    add=[('590040','https://www.nottinghamforest.co.uk/news/2026/april/21/sinclair-extends-forest-stay/','JimmySinclairForestofficialextension2026-04-21,19y,joined2021,sourceID590040'),('718875','https://www.liverpoolfc.com/teams/academy/mor-talla-ndiaye','MorTallaNdiayeSenegalCBsignedJan2026fromAmitie,stableimportedPL718875namevariantverified'),('718875','https://www.liverpoolfc.com/news/liverpool-complete-signing-mor-talla-ndiaye','OfficialNdiayesigning09Jan2026,turned18thatmonthfromAmitieSenegal'),('608028','https://www.arsenal.com/academy/players/khari-ranson','OfficialKhariRansonGKEnglandDOB2007-09-13,wholeheadportraitvariantrequired'),('645551','https://www.arsenal.com/academy/players/ceadach-o-neill','OfficialCeadachONeillNIRfromLinfieldDOB2008-04-10')]
    specs.extend({'id':sid,'profile':url,'evidence':e} for sid,url,e in add)
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
