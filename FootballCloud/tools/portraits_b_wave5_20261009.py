"""B-only next public-source photo batch; preserve raw originals."""
import json,sys,re,html
from urllib.parse import urlencode
import portraits_b_20261009 as b
OUT=b.OUT
if sys.argv[1]=='add':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:
        if s.get('replace'):s.pop('replace')
    add=[
    {'id':'616957','profile':'https://cdn.whufc.com/en/teams/mens-team/joshua-ajala','image':'https://contentfulproxy.stadion.io/zl2jjr3puakk/4qi7HmpRJKx9a9oCm9F1Cf/549749097c8e37eb54984a251552d9a5/66_Ajala_Profile.png?f=face&fit=fill&fm=webp&h=1274&w=1274','web_confirmed':True,'evidence':'Official JoshuaAjala profile image66 Ajala Profile Image explicitly linked, DOB2006-11-13 England; joinedChelsea2023, exactWestHamimportnameJoshuaAjalaPL616957.'},
    {'id':'640108','profile':'https://www.newcastleunited.com/en/teams/mens-team/antonio-cordero','image':'https://images.ctfassets.net/9ec6988xevcz/1uhyC0cAHqk17cDYQKuu7m/be6e613e717c4ab51d57b9dc6e9b86e9/Antonio_Cordero__Cadiz_.jpg?w=600','web_confirmed':True,'evidence':'OfficialNUFC AntonioCordero profile observedasset exactname AntonioCordero Cadiz;fullnameAntonioCorderoCampilloimportrosterNUFCID640108,originalsavedhistoricalofficialHTML.'},
    {'id':'627888','profile':'https://www.wolves.co.uk/news/academy/20231122-gracey-signs-first-professional-contract/','image':'https://www.wolves.co.uk/media/s3xbmmbn/josh-gracey-1.jpg','web_confirmed':True,'evidence':'OfficialJoshGracey professionalcontract article and exactnamedJoshGraceyphoto; matchesWolvesimportedJoshGracey627888.'}
    ]
    specs.extend(add);(OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='commons-tj':
    u='https://commons.wikimedia.org/w/api.php?'+urlencode({'action':'query','format':'json','titles':'File:TJ Carroll 28102025 (1).jpg','prop':'imageinfo','iiprop':'url|extmetadata'})
    try:
        doc=b.read(u).decode('utf-8');(OUT/'618027-commons.json').write_text(doc,encoding='utf-8');print(doc[:8000])
    except Exception as e:print(e)
elif sys.argv[1]=='next':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    add=[
    {'id':'589507','profile':'https://www.wolves.co.uk/news/academy/20230210-chiwome-rewarded-with-professional-contract/','image':'https://www.wolves.co.uk/media/29383/0902-chiwome-website1.jpg','web_confirmed':True,'evidence':'OfficialLeonChiwome firstpro2023-02-10 namedprofilecachedHTMLobservedimage29383, Brightonborn17fromAFCWimbledon2022; matchesWolvesPL589507.'},
    {'id':'580919','profile':'https://live.mancity.com/news/eds-academy/tyrone-samba-dad-chris-inspiration-63896824','image':'https://www.mancity.com/meta/media/yamld1oc/dl408092-f.jpg?width=976','web_confirmed':True,'evidence':'OfficialTyroneSamba namedinterview inlineimage21 immediatelyprecedingquotehisbirthday; olderbrotherFloydalsoCity, fatherChrisSamba. StableimportedPL580919nameTyrone.'},
    {'id':'610818','profile':'https://sport.news.am/arm/news/164891/','evidence':'CredibleArmeniaNEWS.am FinnGeragusyannationalteamintroductionarticle2026-03-06 namesSunderlandstrikerArmeniaU21,linkedFFAofficialinterview.'},
    {'id':'608028','profile':'https://www.arsenal.com/academy/players/khari-ranson','replace':True,'evidence':'OfficialKhariRanson profile fairretry after transient10054, DOB2007-09-13 England.'}
    ]
    specs.extend(add);(OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='fetch-khari-pdf':
    from PIL import Image
    import fitz
    u='https://www.colfes.com/wp-content/uploads/2024/09/Khari-Arsenal-Programme.pdf'
    blob=b.read(u);(OUT/'khari-original-programme.pdf').write_bytes(blob)
    doc=fitz.open(stream=blob,filetype='pdf')
    for n,page in enumerate(doc):
        page.get_pixmap(matrix=fitz.Matrix(1.5,1.5)).save(str(OUT/('khari-programme-page'+str(n+1)+'.png')))
        for k,image in enumerate(page.get_images(full=True)):
            data=doc.extract_image(image[0]);f=OUT/'originals'/('khari-programme-original-'+str(n+1)+'-'+str(k)+'.'+data['ext']);f.write_bytes(data['image']);print(str(f),data['width'],data['height'])
elif sys.argv[1]=='khari-full':
    sid=sys.argv[2] if len(sys.argv)>2 else '608028'
    rows=b.rows();p=next(p for p in rows if p['source_id']==sid);doc=(OUT/(sid+'-club.html')).read_text(encoding='utf-8')
    urls=list(dict.fromkeys(re.findall(r'https://assets.arsenal.com/prod/images/portrait_1080_1920/[^"<>\s\\]+',html.unescape(doc))))
    print(urls)
    if urls:
        p.setdefault('superseded_candidates',[]).append({k:p.get(k) for k in ['image_url','local_original_path','sha256','size']})
        b.download(p,p['profile_url'],urls[0],p['identity_evidence']);print(p['local_original_path'],p['size']);b.save(rows)
    for m in list(re.finditer('Ceadach|oneill|o-neill',doc,re.I))[:4]:print(doc[m.start()-150:m.start()+300])
elif sys.argv[1]=='burnley-imgs':
    for sid,term in [('644593','McMahon'),('704232','Brierley'),('704962','Clark')]:
        f=OUT/(sid+'-club.html');doc=f.read_text(encoding='utf-8') if f.exists() else ''
        for m in list(re.finditer(term,doc,re.I))[:7]:print(sid,doc[max(0,m.start()-200):m.start()+600])
elif sys.argv[1]=='wave6':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    add=[
    {'id':'704232','profile':'https://www.burnleyfootballclub.com/media-article/brierley-earns-first-professional-contract','image':'https://contentful-assets.yinzcam.com/images/pxdskn6sumdq/3FcTCn7afP6vQhO6vi9UHX/7a2fb2e788513a5dfb623060032309c7/517e6b8d-46d8-48a3-81fd-78c4636c19a3.jpg?clxf=t_general_large','web_confirmed':True,'evidence':'OfficialGeorgeBrierley firstpro2026-02-05 article inlineImage1 explicitlinked, DOB2007-11-20 officialprofile704232 matchesstablePLIDandBurnley.'},
    {'id':'644593','profile':'https://www.burnleyfootballclub.com/media-article/mcmahon-brown-agrees-two-year-deal','name':'McMahon','replace':True,'evidence':'OfficialKianMcMahonBrown firstpro2026-07-10 source, exactnamedMcMahon photo; BurnleyIrelandU17WorldCupstriker,stablePL644593.'},
    {'id':'647960','profile':'https://burnleyfootballclub.com/player/oliver-pimlott','name':'Pimlott','evidence':'OfficialhistoricalnamedOliPimlottprofileDOB2007-04-07; exactfullnameOliverPimlottstablePL647960 BurnleyDEF.'},
    {'id':'658013','profile':'https://next.gc.afcbournemouthservices.co.uk/news/2026/september/15/charlie-stevens-signs-first-professional-contract-/','evidence':'OfficialBournemouthCharlieStevensfirstpro2026-09-15 19yearoldlocallybornacademyU8;WalesDOB2007-05-31 officialUEFA250184957.'},
    {'id':'645551','profile':'https://www.arsenal.com/academy/players/ceadach-oneill','replace':True,'evidence':'OfficialCeadachONeill Arsenal fromLinfield NorthernIrelandDOB2008-04-10, fairretry transientnetworkreset.'}
    ]
    specs.extend(add);(OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='wave7':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    add=[
    {'id':'647960','profile':'https://www.burnleyfootballclub.com/media-article/loan-move-for-pimlott','name':'Pimlott','evidence':'OfficialBurnleyloanPimlottHarrogate2026-08-21 namedPimlottBlackburnactionimage, 19leftbackmatchesOliverPimlottPL647960.'},
    {'id':'647960','profile':'https://www.harrogate-news.co.uk/2026/08/24/oliver-pimlott-signed-on-loan-to-harrogate-town-afc/','evidence':'NamedHarrogateInformer localnews OliverPimlottloanBurnley19number22, exactnamedphoto.'},
    {'id':'680832','profile':'https://www.tottenhamhotspur.com/news/986030/gallery-up-and-running-in-the-under-18-premier-league-cup','evidence':'Officialgallery2024-10-07 explicitTyeHallcaption image13, verify adjacentcaptionandreadactualsourcebeforeassignment.'},
    {'id':'629068','profile':'https://www.irishfa.com/news/2024/january/jd-academy-team-to-face-australia-this-month','evidence':'OfficialIFA exactnamedBraidenGrahamPointingimageandcaption AustralianmatchJan2023; Linfieldpast,Evertoncurrentverified DOB2007-11-07.'},
    {'id':'623095','profile':'https://www.qpr.co.uk/news/2025/january/29/yang-min-hyeok-joins-qpr-on-loan/','evidence':'OfficialQPRYangMinHyeok2025-01-29loanSpursfromGangwon18SouthKorea,DOB2006-04-16; namedphotolink.'},
    {'id':'623095','profile':'https://www.ccfc.co.uk/news/2026/january/06/sky-blues-snap-up-yang-min-hyeok-on-loan-from-tottenham-hotspur/','evidence':'OfficialCoventryYangMinHyeokloanTottenham2026-01-06; SouthKorea19Spursidentity.'},
    {'id':'611926','profile':'https://www.liverpoolfc.com/teams/academy/amara-nallo','replace':True,'evidence':'OfficialcurrentAmaraNalloLiverpoolacademyprofile; seekuncroppedstudioportraitwithfullhairratherthaninterviewcollage.'}
    ]
    specs.extend(add);(OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
elif sys.argv[1]=='inspect-named':
    for sid,term in [('680832','Tye Hall'),('623095','Yang'),('629068','Graham'),('644593','McMahon'),('704962','thumbnail')]:
        f=OUT/(sid+'-club.html');doc=f.read_text(encoding='utf-8') if f.exists() else ''
        for m in list(re.finditer(term,doc,re.I))[-5:]:print(sid,doc[max(0,m.start()-600):m.start()+600])
elif sys.argv[1]=='named-assets':
    for sid in sys.argv[2:]:
        doc=(OUT/(sid+'-club.html')).read_text(encoding='utf-8')
        urls=list(dict.fromkeys(re.findall(r'https?://[^"<>\s\\]+',html.unescape(doc))))
        print(sid,[u for u in urls if re.search('thumbnail|images.ctf|contentful-assets|\.jpg|\.jpeg',u) and not re.search('cmscdnus|LOGO|logo|Frame|shared',u)])
elif sys.argv[1]=='fix-gracey':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='627888')
    url='https://www.wolves.co.uk/news/academy/20240710-202425-wolves-academy-scholars-inducted/'
    p['profile_url']=url;p['identity_evidence'][0].update(url=url,details='Official2024/25academy scholars induction announcement exactJoshGracey heading Goalkeeper,Portadown/Glenavon then namedjosh-gracey-1.jpg photo. Independentcrossreviewroot/data_audit confirmedexactimage9. Firstprofessionalcontract subsequent2025-01-14,notincorrect2023profile.')
    p['search_log'].append({'action':'IndependentcrossreviewsourceURLcorrection','verified_profile_url':url,'reason':'Photo source is2024scholar induction, prior20231122 speculative profileincorrect; sourceimage exactnamedconfirmed.'});b.save(rows)
elif sys.argv[1]=='wave8':
    specs=json.loads((OUT/'specs.json').read_text(encoding='utf-8'))
    for s in specs:s.pop('replace',None)
    add=[
    {'id':'680832','profile':'https://www.tottenhamhotspur.com/news/986030/gallery-up-and-running-in-the-under-18-premier-league-cup','image':'https://resources.thfc.pulselive.com/photo-migration/migration/b30c8065-4a6a-4a65-b35b-79aa8f392fbf/18.jpg?width=752&height=412','web_confirmed':True,'evidence':'Officialgallery src image18.jpg immediatelyfollowedcaption TyeHallinsecond-halfaction, exactsourceHTMLcached680832; profile680832DOB2007-10-01England.'},
    {'id':'704962','profile':'https://www.burnleyfootballclub.com/player-profile/704962','image':'https://images.ctfassets.net/pxdskn6sumdq/media_1xrrvby/3c6acbc780f7b52422603fc7f976e487/thumbnail.jpg?__w=1920&__h=1080','web_confirmed':True,'evidence':'OfficialEllisClarkprofile704962 latestsourceData video ELLISCLARKREACTIONBURNLEYU21VLEEDSU21 andfeature/posterImage thumbnail bindsexactassetmedia_1xrrvby, DOB2007-06-26Scotland.'},
    {'id':'629068','profile':'https://www.irishfa.com/news/2024/january/jd-academy-team-to-face-australia-this-month','image':'https://www.irishfa.com/media/52163/braiden-graham-pointing.png','web_confirmed':True,'replace':True,'evidence':'OfficialIFA actualuncropped namedbraiden-graham-pointing.png photo andcaption BraidenGrahamcelebratesagainstAustraliaJan2023. Old500x250ogclippedhair; seekfullraw.'},
    {'id':'606796','profile':'https://www.newcastleunited.com/en/news/introducing-adam-harrison-the-teenage-goalkeeper-in-the-squad-for-bayer','replace':True,'evidence':'OfficialAdamHarrisonstandalonebio exactnameDOB2006-10-20 EnglandgoalkeeperPonteland; stablePL606796 matched.'},
    {'id':'601956','profile':'https://www.wolves.co.uk/news/mens-first-team/20260826-olagunju-as-a-kid-you-work-hard-for-this/','replace':True,'evidence':'OfficialSaheedOlagunju seniorWolvesdebut19yearsCB2026-08-25vsSheffWed, EnglandyouthfromChelsea2024; exactnamesource.'},
    {'id':'678552','profile':'https://www.ecuavisa.com/futbol-internacional/malcom-dacosta-firmo-nuevo-contrato-bournemouth-premier-league-20260522-0060.html','evidence':'CredibleEcuadorTV Ecuavisa namedMalcomDacostaBournemouthcontractphotocaption2026-05-22,18yoEcuador, notolderbrotherMichael.'}
    ]
    specs.extend(add);(OUT/'specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2),encoding='utf-8')
