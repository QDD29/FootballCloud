"""B-owned incremental public-source batch; manual review required afterward."""
import json,sys,re,html,shutil,hashlib
from pathlib import Path
import portraits_b_20261009 as b
OUT=b.OUT
if sys.argv[1]=='wave13':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    specs.extend([
      {'id':'658013','profile':'https://pooletownfc.co.uk/player/charlie-stevens/','image':'https://media.touchlinefc.co.uk/pooletown/2025/04/07135041/929A0453-e1744906440740.jpg','replace':True,'web_confirmed':True,'evidence':'OfficialPooleCharlieStevens namedprofile exactimage28 linked, PoolebornCherriesworkexperienceloanWalesU18 history; matchesPL658013 Bournemouth anddistinctfromolderPlymouthParkwayCharlieStevens.'},
      {'id':'678552','profile':'https://www.eldiario.ec/deportes/malcom-dacosta-el-ecuatoriano-que-sigue-ganando-espacio-en-el-bournemouth-de-marco-rose-16072026/','image':'https://img.eldiario.ec/upload/2026/07/17161D524C43436D14100F55564941731F171A18534A40771012-1200x800.webp','web_confirmed':True,'evidence':'CredibleEcuador ElDiario July16 2026 caption explicitMalcomDacostaGonzalez training Bournemouthfirstteam officialBournemouthphoto credit;18year born2008-04-17 SpanishEcuador midfielder, distinguishesbrotherMichael2005. StablePL678552 exactfullname.'},
      {'id':'601956','profile':'https://www.chelseafc.com/en/news/article/saheed-olagunju-departs-on-permanent-transfer','image':'https://res.cloudinary.com/chelsea-production/image/upload/v1/editorial/news/2024/08/30/Saheed_Olagunju','replace':True,'web_confirmed':True,'evidence':'OfficialChelsea exactnamedSaheedOlagunju departurephotoasset observedpage; stripc_fit,h630,w1200transform toretain original forclearportrait. Wolves permanenttransfer CharltonUnder12 historymatchesPL601956.'},
      {'id':'618027','profile':'https://www.avfc.co.uk/teams/u21/theodorecarroll','image':'https://images.gc.avfcservices.co.uk/fit-in/2400x1350/9b52d8f0-ac5d-11f1-8c65-91934b47dba4.webp','replace':True,'web_confirmed':True,'evidence':'Fairretry priortransient10054 only. A agent officialpublicVillaTeamsUnder21namedTJCarroll img, profileTheodoreCarroll, stablePL618027, priorCommons independentlyknownsameplayer.'},
    ])
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='yang-requests':
    import requests
    def reader(u):
        r=requests.get(u,timeout=30,headers={'User-Agent':'Mozilla/5.0'});r.raise_for_status();return r.content
    b.read=reader
    sys.argv[1]='yang'
    exec(Path(__file__).read_text(encoding='utf-8'))
elif sys.argv[1]=='wave12':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    specs.extend([
      {'id':'589117','profile':'https://www.chorleyfc.com/blogs/news/murray-campbell-returns-to-burnley','replace':True,'evidence':'OfficialChorley namedMurrayCampbell departure2025-01-24 singleplayerimage, 18yoCBloanfromBurnleyStMirrenSep2023 biography; replacesScotlandmulti-playerholdPL589117.'},
      {'id':'589117','profile':'https://www.thenpl.co.uk/articles/warrington-rylands-sign-young-burnley-defender','replace':True,'evidence':'OfficialNorthernPremierLeague2025-04-02 headlineMurrayCampbell RylandsloanfromBurnley photo creditedChorley, formerStMirrenSep2023 identitymatchesPL589117.'},
      {'id':'601956','profile':'https://www.chelseafc.com/en/news/article/saheed-olagunju-departs-on-permanent-transfer','evidence':'OfficialChelsea SaheedOlagunju academydefender transferWolves2024, academyCharltonUnder12 matchesstablePL601956; exactnamedonlysubjectphotoseek.'},
      {'id':'610818','profile':'https://www.uefa.com/uefaeuropaleague/clubs/players/250226095--finn-geragusian/','evidence':'OfficialUEFA currentSunderlandFinnGeragusian profile stableUEFA250226095, matchesname+club PL610818; actualnamedphotoifpublished.'},
    ])
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='charlie-adopt':
    from PIL import Image
    rows=b.rows();p=next(p for p in rows if p['source_id']=='658013');f=OUT/'originals/charlie-poole-21-2.jpeg';im=Image.open(f);sha=hashlib.sha256(f.read_bytes()).hexdigest()
    p.update(profile_url='https://media.touchlinefc.co.uk/pooletown/2025/04/25180059/PTFC-v-Chertsey-26-April-2025-WEB.pdf',image_url='PDF embedded image XREF1053 physicalpage21 printedpage40',local_original_path=str(f),sha256=sha,size=list(im.size),format=im.format,status='pending_visual_review',attribution='Poole Town FC official match programme2025-04-26 page40; embedded rawphoto retained, copyright remains with originalpublisher.',identity_evidence=[{'source':'OfficialPooleTown matchprogramme namedindividualplayerprofile','url':'https://media.touchlinefc.co.uk/pooletown/2025/04/25180059/PTFC-v-Chertsey-26-April-2025-WEB.pdf','details':'Printedpage40 CharlieStevens midfielder, Poolebornwork-experience loanfromCherries,WalesU18formerU16/U17. Namedportraitbottomleft linkedPDFxref1053 whose imageboundrectcontainsCharlieStevenssection only. Fullraw150x209 openedmanually completehead. MatchesPL658013 BournemouthWales2007-05-31.'}])
    p['visual_review']={'date':'2026-10-09','method':'view_image renderedPDFphysicalpage21 and extractedrawimage2','finding':'Single namedCharlieStevens fullhead andneck, Poole redblack shirt. Small150x209 rawresolution, face~50pixels; held quality pendinglargeroriginal, identityverified.'};b.save(rows);print(f,im.size)
elif sys.argv[1]=='public-fetch':
    import requests,concurrent.futures
    targets={
      '678552':'https://www.ecuavisa.com/futbol-internacional/malcom-dacosta-firmo-nuevo-contrato-bournemouth-premier-league-20260522-0060.html',
      '610818':'https://sport.news.am/arm/news/164891/',
      '601956':'https://www.wolves.co.uk/news/academy/20240830-olagunju-checks-in-from-chelsea/',
      '630668':'https://www.evertonfc.com/news/2026/january/14/olayiwola-signs-first-professional-contract/',
      '589117':'https://www.burnleyfootballclub.com/player-profile/589117',
    }
    def fetch(kv):
        sid,u=kv
        try:
            r=requests.get(u,timeout=25,headers={'User-Agent':'Mozilla/5.0','Accept':'text/html,application/xhtml+xml','Accept-Language':'en-GB,en;q=0.9'});print(sid,r.status_code,len(r.content),r.headers.get('Content-Type'),flush=True)
            if r.ok and r.content:(OUT/(sid+'-public.html')).write_text(r.text,encoding='utf-8')
        except Exception as e:print(sid,type(e).__name__,str(e)[:200],flush=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(fetch,targets.items()))
elif sys.argv[1]=='yang':
    from urllib.parse import urlencode
    u='https://commons.wikimedia.org/w/api.php?'+urlencode({'action':'query','format':'json','titles':'File:240626 FC 서울 vs 강원 (양민혁).jpg','prop':'imageinfo','iiprop':'url|extmetadata'})
    doc=b.read(u).decode('utf-8');(OUT/'623095-commons.json').write_text(doc,encoding='utf-8')
    js=json.loads(doc);info=next(iter(js['query']['pages'].values()))['imageinfo'][0]
    rows=b.rows();p=next(p for p in rows if p['source_id']=='623095')
    b.download(p,info['descriptionurl'],info['url'],[{'source':'WikimediaCommons named photo and official Spurs roster','url':info['descriptionurl'],'details':'Commons depictsYangMinHyuk atFCSeoulvsGangwon2024-06-26, matchesfullnameYangMinHyeok/Korean양민혁, born2006-04-16 SouthKorea GangwontoSpurs2024 signed joinedJan2025, importedPL623095.'}])
    p['birth_date']='2006-04-16';p['nationality']='South Korea';p['license']={'name':'CC BY-SA 4.0','url':'https://creativecommons.org/licenses/by-sa/4.0/','author':'Explicit','file_page':info['descriptionurl']};p['attribution']='Explicit, YangMinHyuk atFCSeoulvsGangwon2024-06-26, CC BY-SA4.0 https://creativecommons.org/licenses/by-sa/4.0/ ; indicate portrait cropping and retain same license.'
    b.save(rows);print(p['local_original_path'],p['size'])
elif sys.argv[1]=='poole-pdf':
    import fitz
    u='https://media.touchlinefc.co.uk/pooletown/2025/04/25180059/PTFC-v-Chertsey-26-April-2025-WEB.pdf'
    blob=b.read(u);(OUT/'charlie-stevens-poole-programme.pdf').write_bytes(blob);doc=fitz.open(stream=blob,filetype='pdf')
    for n,page in enumerate(doc):
        txt=page.get_text()
        if 'Charlie Stevens' in txt or 'CHARLIE STEVENS' in txt:
            print(n+1,txt,flush=True);page.get_pixmap(matrix=fitz.Matrix(1.5,1.5)).save(str(OUT/('charlie-poole-page'+str(n+1)+'.png')))
            for k,im in enumerate(page.get_images(full=True)):
                x=doc.extract_image(im[0]);f=OUT/'originals'/('charlie-poole-'+str(n+1)+'-'+str(k)+'.'+x['ext']);f.write_bytes(x['image']);print(str(f),x['width'],x['height'])
elif sys.argv[1]=='reject-finn':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='610818')
    p.setdefault('rejected_candidates',[]).append({k:p.get(k) for k in ['profile_url','image_url','local_original_path','sha256','size']})
    p.setdefault('rejected_profiles',[]).append(p['profile_url']);p['local_original_path']=None;p['status']='searching'
    p['visual_review']={'date':'2026-10-09','method':'Full original individually opened with view_image','finding':'REJECTED: Academy of Light building photo; not a person. Generic ogimage unsuitable.'};b.save(rows)
elif sys.argv[1]=='wave11':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    specs.extend([
      {'id':'577731','profile':'https://www.avfc.co.uk/teams','image':'https://images.gc.avfcservices.co.uk/fit-in/2400x2400/9b5dae60-ac5d-11f1-b0ae-a512a187c0d9.png','replace':True,'web_confirmed':True,'evidence':'Parent explicitly requested higherresolution same official BenBroggio asset; verifiedVillaUnder21loanedStevenage exactimg key9b5dae60-ac5d-11f1-b0ae-a512a187c0d9, onlyfit-in sizechanged, personidentitystable.'},
      {'id':'644593','profile':'https://www.burnleyfootballclub.com/player-profile/644593','image':'https://contentful-assets.yinzcam.com/images/pxdskn6sumdq/7qz1m6PouAf7CQbp3gmDXc/1da757e497b1ea6109d8777ada17d68b/JR__25-08_-7.jpg?clxf=t_general_medium','web_confirmed':True,'evidence':'ActualprofileDOM src/data-real-src exactMcMahonBrownstanding featureImage forofficialloan2026-08-31Shrewsbury. RawctfJPEGtruncated, use actualpublishedimageproxyobservednotguess.'},
      {'id':'659290','profile':'https://www.fc-annecy.fr/news/fiche-actualite/mohamed-kone-arrive-en-pret','image':'https://www.fc-annecy.fr/uploads/65a0e86251d26/dsc07177.jpg','replace':True,'web_confirmed':True,'evidence':'OfficialAnnecyMohamedKone arrivalannouncement2026-07-17 actualmainhero data-src containsoriginal/uploads/65a0e86251d26/dsc07177.jpg; supersede genericogsharelogo. ASECofficialDOB2007-07-03, Villa2025, IvoryCoastmid identitystablePL659290.'},
      {'id':'610818','profile':'https://sportsbyte.sunderland.ac.uk/2025/03/19/finn-geragusian-shines-as-young-black-cats-get-back-to-winning-ways/','evidence':'UniversitySunderlandjournalismSportsByte exactnamedFinnGeragusian article2025-03-19 SAFCyouthtwo-goalmatch, includesofficialSAFCAcademytweet. ClubmatchedPL610818, inspectactualphotoidentity.'},
      {'id':'610818','profile':'https://www.foxsports.com/soccer/finn-geragusyan-player-bio','evidence':'FOXSports exactnamedFinnGeragusyan Sunderlandforward profile; stablePL610818 exactfullname andclub, no birthdayguessconflicting27/28Oct2007.'},
    ])
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='wave10':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    specs.extend([
      {'id':'643000','profile':'https://www.avfc.co.uk/teams/u18/rhysoakley','image':'https://images.gc.avfcservices.co.uk/fit-in/2400x1350/352eaa30-ac5e-11f1-9390-359356b14ce2.webp','web_confirmed':True,'evidence':'A agent public browser inspected current VillaUnder18namedRhysOakley imgsrc and /teams/u18/rhysoakley profile. StablePL643000 RhysOakley Villa goalkeeper DOB2008-09-16.'},
      {'id':'644593','profile':'https://www.burnleyfootballclub.com/media-article/loan-move-for-mcmahon-brown','image':'https://images.ctfassets.net/pxdskn6sumdq/7qz1m6PouAf7CQbp3gmDXc/1da757e497b1ea6109d8777ada17d68b/JR__25-08_-7.jpg','web_confirmed':True,'evidence':'OfficialKianMcMahonBrown IDprofile644593 containsbound latestarticle LOANMOVEFORMCMAHONBROWN featureImage titleMcMahonBrownstanding exactJR25-08-7 rawasset; officialannouncement 2026-08-31 ShrewsburyTown loan18years Ireland DOB2008-08-03.'},
      {'id':'659290','profile':'https://www.fc-annecy.fr/news/fiche-actualite/mohamed-kone-arrive-en-pret','evidence':'OfficialAnnecy namedMohamedKone arrival Villa July2026; ASEC officialDOB2007-07-03 academy2019-2025 toVillaJul2025 identitymatchesPL659290. NotolderIvorianGKsame name.'},
      {'id':'659290','profile':'https://www.asec.ci/news/mohamed-kone-nouvelle-pepite-daston-villa','evidence':'OfficialASEC formeracademyplayer MohamedKone born2007-07-03 toVillaU21 July2025 explicitbiographicalidentity.'},
      {'id':'601956','profile':'https://www.wolves.co.uk/news/academy/20240830-olagunju-checks-in-from-chelsea/','evidence':'OfficialWolves SaheedOlagunju fromChelsea2024-08-30 centraldefender17years EnglandU17 born2007 identitymatchesstablePL601956.'},
      {'id':'630668','profile':'https://www.evertonfc.com/news/2026/january/14/olayiwola-signs-first-professional-contract/','evidence':'OfficialEverton exactcanonicalarticle linked in2025-26 Evertonseason footnote73 Olayiwola firstpro2026-01-14 through2028, stablePL630668 MalikChibekeBabtundeOlayiwola DOB2009-01-08 Englandmidfielder.'},
      {'id':'610818','profile':'https://sport.news.am/arm/news/164891/','replace':True,'evidence':'PublicNEWS.am exactnamedFinnGeragusyan ArmeniaNationalteamintroductionfromSunderlandU21forward2026-03-06 includesFFAofficialinterview; inspectmainarticleimage manually if noog.'},
    ])
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='add':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    specs.extend([
      {'id':'664015','profile':'https://www.avfc.co.uk/teams/u21/leonrouth','image':'https://images.gc.avfcservices.co.uk/fit-in/2400x1350/9b6e9e50-ac5d-11f1-98e9-21a2832348dd.webp','web_confirmed':True,'evidence':'A agent public browser inspected Villa /teams Under21 namedimgLeonRouth andlink /teams/u21/leonrouth; stablePL664015 LeonRouth Villa, DOB2007-11-30 corroborated public profile.'},
      {'id':'618027','profile':'https://www.avfc.co.uk/teams/u21/theodorecarroll','image':'https://images.gc.avfcservices.co.uk/fit-in/2400x1350/9b52d8f0-ac5d-11f1-8c65-91934b47dba4.webp','replace':True,'web_confirmed':True,'evidence':'A agent public browser inspected Villa /teams Under21 namedimgTJCarroll andlinktheodorecarroll; fullnameTheodoreJamesCarroll matchesPL618027 TJCarroll Villa2005-08-31. Supersedes blurred Commons fieldphoto.'},
      {'id':'577731','profile':'https://www.avfc.co.uk/teams','image':'https://images.gc.avfcservices.co.uk/fit-in/160x160/9b5dae60-ac5d-11f1-b0ae-a512a187c0d9.png','replace':True,'web_confirmed':True,'evidence':'A agent public browser inspected named BenBroggio image Villa Under21 loanedStevenage roster; stablePL577731 BenBroggio Villa DOB2007-01-29; exactobserved160x160publishedsource.'},
      {'id':'644593','profile':'https://burnleyfootballclub.com/content/mcmahon-brown-excited-for-u17-world-cup-in-qatar','image':'https://images.ctfassets.net/pxdskn6sumdq/1jgyaQiLsDFQeyOeDKqTaC/d7a2cc06340ca540f769adb32ddd9003/cde47b6e-ac2a-4ab1-ad02-0e8effc96768.jpg?__w=2400&__h=1350','web_confirmed':True,'evidence':'Officialsource-IDprofile644593 latestarticle title MCMAHON-BROWN EXCITED FOR U17 WORLD CUP IN QATAR exactImage4 asset observedcachedHTML; officialwebarticle2025-11-04 confirmednamedKianMcMahonBrown IrelandU17 DOB2008-08-03.'},
      {'id':'704962','profile':'https://www.burnleyfootballclub.com/player-profile/704962','image':'https://contentful-assets.yinzcam.com/images/pxdskn6sumdq/media_1xrrvby/3c6acbc780f7b52422603fc7f976e487/thumbnail.jpg?clxf=t_general_medium','web_confirmed':True,'evidence':'OfficialEllisClarkprofile704962 namedreactionvideo feature/posterImage exactthumbnail asset observedcachedHTML; different actual officialpublishedproxy afterctfassetfailure, DOB2007-06-26Scotland.'},
      {'id':'611926','profile':'https://www.hjk.fi/uutiset/amara-nallon-pelit-hjkssa-ohi','replace':True,'evidence':'OfficialHJK2026-10-03 AmaraNallo injuryloanreturn LiverpoolU21captain19CB officialnamedphoto; stablePL611926 LiverpoolWestHamacademyhistory.'},
      {'id':'574398','profile':'https://www.cpfc.co.uk/news/first-team/who-is-franco-umeh-crystal-palace/','image':'https://media-cdn.incrowdsports.com/aeb0d67e-77df-4e3c-98bd-7a0b31531e31.jpg','replace':True,'web_confirmed':True,'evidence':'OfficialWhoIsFrancoUmeh2024-02-19 exactoriginalphotoasset from existing verified source; remove crop query to restore completehead. StablePL574398 fullnameFrancoUmehChibueze PalaceformerCorkCity.'},
    ])
    (OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='bradley-copy':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='645618')
    src=OUT.parent/'portraits_a/originals/GAME_FC26_PLAYER_80816.webp'
    from PIL import Image
    blob=src.read_bytes();im=Image.open(src);im.load();sha=hashlib.sha256(blob).hexdigest()
    dst=OUT/'originals'/('p645618-'+sha[:10]+'.webp');dst.write_bytes(blob)
    p.setdefault('superseded_candidates',[]).append({k:p.get(k) for k in ['profile_url','image_url','local_original_path','sha256','size','license','attribution']})
    p.update(profile_url='https://www.avfc.co.uk/teams',image_url='https://images.gc.avfcservices.co.uk/fit-in/2400x2400/d73e4bf0-adc6-11f1-9c6f-0527f590e562.png',local_original_path=str(dst),sha256=sha,size=list(im.size),format=im.format,status='pending_visual_review',license=None,attribution='Aston Villa official team directory; copyright remains with publisher, no open license asserted.',identity_evidence=[{'source':'A agent public browser named official Villa Under21 Loaned Out directory','url':'https://www.avfc.co.uk/teams','details':'img altBurrowes, displayBradBurrowes loanedWigan; exactsourceavatar keyd73e4bf0-adc6-11f1-9c6f-0527f590e562. Brad/BradleyBurrowes matches stablePL645618 Villa and independently Commons sameplayer. Asset copied verbatim from A GAME80816 original, displaymappingonly, noREAL/GAMEbusinessmerge.'}])
    p['search_log'].append({'action':'Copied officialpublishedrawfromA独占审计','path':str(src),'sha256':sha});b.save(rows);print(dst,im.size)
elif sys.argv[1]=='inspect':
    for sid in sys.argv[2:]:
        f=OUT/(sid+'-club.html');doc=f.read_text(encoding='utf-8') if f.exists() else ''
        print(sid,re.findall('<title>(.*?)</title>',doc,re.S)[:1])
        for tag in re.findall('<(?:img|meta)[^>]+>',doc):
            if 'src' in tag or 'og:image' in tag:print(tag[:1500])
elif sys.argv[1]=='cache-inspect':
    for sid in sys.argv[2:]:
        f=OUT/(sid+'-club.html');doc=f.read_text(encoding='utf-8') if f.exists() else ''
        print(sid,len(doc),doc[:300])
        for term in ['Geragus','164891','Dacosta','og:image']:
            for m in list(re.finditer(term,doc,re.I))[:4]:print(doc[max(0,m.start()-150):m.start()+500])
