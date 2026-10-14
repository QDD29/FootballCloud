"""Public-source final B candidates; exclusively writes B originals/evidence."""
import sys,json,re,concurrent.futures,requests
from pathlib import Path
import portraits_b_20261009 as b
OUT=b.OUT
if sys.argv[1]=='adopt-cordero':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='640108');q=next(q for q in p['alternate_candidates'] if q['sha256'].startswith('7ef7078273'))
    p.setdefault('superseded_candidates',[]).append({k:p.get(k) for k in ['profile_url','image_url','local_original_path','sha256','size','license','attribution','visual_review']});p.update(q);p.update(birth_date='2006-11-14',nationality='Spain');b.save(rows);print(p['local_original_path'])
elif sys.argv[1]=='cordero-images':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='640108')
    for sid,source in [('1','https://www.cadizcf.com/noticias/antonito-cordero-cedido-por-newcastle-united'),('2','https://www.cadizcf.com/noticias/antonito-cordero-el-apoyo-de-la-aficion-ha-sido-muy-importante-para-mi')]:
        doc=(OUT/('640108-cadiz-'+sid+'.html')).read_text(encoding='utf-8');url=b.candidates(doc,source,'Antoñito Cordero')[0];q={'source_id':'640108'}
        try:b.download(q,source,url,[{'source':'Cadiz official AntoñitoCordero namedloan/individualinterview primaryimage','url':source,'details':'FullnameAntonioJoseCorderoCampillo, DOB2006-11-14JerezSpain, Newcastle→Westerlo→Cadiz, matchesstablePL640108. Actualobservedog/mainheader imageincached640108-cadiz-'+sid+'.html.'}]);p.setdefault('alternate_candidates',[]).append(q);print(q['local_original_path'],q['size'],flush=True)
        except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='cordero':
    for k,url in enumerate(['https://www.cadizcf.com/jugadores/antonio-jose-cordero-campillo','https://www.cadizcf.com/noticias/antonito-cordero-cedido-por-newcastle-united','https://www.cadizcf.com/noticias/antonito-cordero-el-apoyo-de-la-aficion-ha-sido-muy-importante-para-mi']):
        try:
            r=requests.get(url,headers={'User-Agent':'Mozilla/5.0'},timeout=25);r.raise_for_status();doc=r.text;(OUT/('640108-cadiz-'+str(k)+'.html')).write_text(doc,encoding='utf-8');print(k,len(doc),flush=True)
            for tag in re.findall('<(?:img|meta)[^>]+>',doc):
                if 'src' in tag or 'og:image' in tag:print(tag[:1600],flush=True)
        except Exception as e:print(k,str(e),flush=True)
elif sys.argv[1]=='adopt-carter':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='577722');q=next(q for q in p['alternate_candidates'] if q['sha256'].startswith('d85b98922a'))
    p.setdefault('superseded_candidates',[]).append({k:p.get(k) for k in ['profile_url','image_url','local_original_path','sha256','size','license','attribution','visual_review']});p.update(q);b.save(rows);print(p['local_original_path'])
elif sys.argv[1]=='carter-new':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='577722');source='https://www.liverpoolfc.com/news/carter-pinnington-joins-west-bromwich-albion'
    url='https://contentfulproxy.stadion.io/rm6ms1yxue4m/1fhIlSwLdUDveyb1X6j0ax/5b7b7eb2f3128836198672e08210feec/carter-pinnington-18062026-v2_b27b515df56c5570f0d40b59af347a40.jpg'
    q={'source_id':'577722'}
    try:b.download(q,source,url,[{'source':'Liverpool2026-06-18 officialnameddeparture exactimage8','url':source,'details':'CarterPinnington formerLiverpoolU7→U21 WestBrompermanenttransfer, Wirralborn matchesPL577722. Originalpublishedasset noimagecropquery alternative forclearhead.'}]);p.setdefault('alternate_candidates',[]).append(q);print(q['local_original_path'],q['size'],flush=True)
    except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='finn-alternate':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='610818')
    source='https://sportaran.com/hy/post/finn-geragusyan-vpervye-popal-v-zayavku-osnovnoj-komandy-sanderlenda-na-match-kubka-anglii/'
    for url in ['https://sportaran.com/media/uploads/2026/03/08/finnsundfa.webp','https://sportaran.com/media/photos/2026/0308/FinnOsnova.webp']:
        try:
            q={'source_id':'610818'};b.download(q,source,url,[{'source':'Sportaran exactnameimgaltFinnGeragusianSunderland webimage54 or53','url':source,'details':'2026-03-08 SunderlandfirstteamFACupfirstcallup,18yoArmeniainternationalFinnGeragusyan. Actualpublishednamedsourcephoto alternative to narrowtoptrainingimage.'}]);p.setdefault('alternate_candidates',[]).append(q);print(q['local_original_path'],q['size'],flush=True)
        except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='lasttwo':
    rows=b.rows()
    targets=[('610818','https://front.stage.dev.fastnews.am/sport/post/geragvousyan-shat-em-vouzvoum-khaghal-hayastani-azgayin-havaqakanvoum','https://images.prod.fastnews.am/uploads/MMelikbekyan/01finngeragusian.jpg','FastNews2025-11-11 namedArmeniaU21 FinnGeragusyan FFA NextGoalinterview photo exactwebimage1. FulltextSunderlandacademy18yo Armeniangrandfather andheight, stablePL610818 FinnGeragusyan matchesnameclub. Thissourceoriginalpreserved.'),('574398','https://www.cpfc.co.uk/news/announcement/franco-umeh-departs-palace-for-portsmouth/','https://media-cdn.cortextech.io/665343fb-81d1-4b96-b7d7-388f959a7aa5.jpg','OfficialCrystalPalace2025-09-01 FrancoUmehdepartsforPortsmouth, exactmainwebimage2 sourceasset. StablePL574398 fullnameFrancoUmehChibueze PalaceCorkCity winger matchesoriginalsource andofficialtransfer.')]
    for sid,profile,url,ev in targets:
        p=next(p for p in rows if p['source_id']==sid)
        try:b.download(p,profile,url,[{'source':'Named public article observed webmainimage','url':profile,'details':ev}]);print(sid,p['local_original_path'],p['size'],flush=True)
        except Exception as e:p['search_log'].append({'profile':profile,'image':url,'error':str(e)});print(sid,str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='malcom':
    rows=b.rows();p=next(p for p in rows if p['source_id']=='678552')
    source='https://www.eluniverso.com/deportes/futbol/quien-es-malcom-dacosta-la-joya-del-bournemouth-que-sorprendio-en-la-convocatoria-de-ecuador-nota/'
    doc=(OUT/'678552-wave14-0.html').read_text(encoding='utf-8');url=b.candidates(doc,source,p['name'])[0]
    try:
        b.download(p,source,url,[{'source':'ElUniverso explicitnamedphoto caption2026-05-24','url':source,'details':'MalcomDacosta Bournemouth midfielder firstEcuadorcallup, photo@Futbolecuador; explicitDOB2008-04-17 AlicanteSpain, motherEcuador. SamecurrentBournemouthPL678552, notolderMichaelDacosta.'}]);p.update(birth_date='2008-04-17',nationality='Ecuador');print(p['local_original_path'],p['size'],flush=True)
    except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='direct':
    rows=b.rows()
    targets=[
      ('630668','https://www.evertonfc.com/news/2026/january/14/olayiwola-signs-first-professional-contract/','https://images.gc.evertonfcservices.co.uk/fit-in/3200x3200/8c1f87d0-f136-11f0-8365-6311baa98692.webp','Parent public browser official article DOM audit/integrity-20261009/malik-official-dom.txt: title and fullnameMalikOlayiwola; img altOlayiwolaSignsFirstProfessionalContract exactsrc/srcset. BirthdayJan8 and justturned17 confirm2009-01-08, Everton England matchesPL630668.'),
      ('590040','https://www.nottinghamforest.co.uk/teams/b-team/jimmy-sinclair','https://images.gc.nffcservices.co.uk/fit-in/2400x1350/73100af0-a84f-11f1-8735-f5659f329ad4.webp','A agent public browser current Forest /teams B TEAM namedJimmySinclair image andlinkedprofile exactsourceasset. StablePL590040 JimmySinclair Forest birthday2006-08-11 corroboratesofficialextension.'),
      ('687076','https://www.nottinghamforest.co.uk/teams','https://images.gc.nffcservices.co.uk/fit-in/2400x2400/be1db690-768d-11f0-b6cf-2ddef2f871f1.jpg','A agent public browser current Forest /teams B TEAM LoanedOut namedLaminSillah Gillingham image160x160 keybe1db690-768d-11f0-b6cf-2ddef2f871f1. Sameofficialasset fit-in2400 only resolution, noidentityinference. StablePL687076 LaminSillah Forest.'),
    ]
    def run(t):
        sid,profile,url,ev=t;p=next(p for p in rows if p['source_id']==sid)
        try:b.download(p,profile,url,[{'source':'Observed official public browser namedimg','url':profile,'details':ev}]);print(sid,p['local_original_path'],p['size'],flush=True)
        except Exception as e:p['search_log'].append({'profile':profile,'image':url,'error':str(e)});print(sid,str(e),flush=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(run,targets))
    b.save(rows)
elif sys.argv[1]=='yang':
    data=json.loads((OUT/'623095-commons.json').read_text(encoding='utf-8'));info=next(iter(data['query']['pages'].values()))['imageinfo'][0]
    rows=b.rows();p=next(p for p in rows if p['source_id']=='623095')
    def req(url):
        r=requests.get(url,headers={'User-Agent':'Mozilla/5.0'},timeout=35);r.raise_for_status();return r.content
    b.read=req
    try:
        b.download(p,info['descriptionurl'],info['url'].split('?')[0],[{'source':'Named Commons originalmetadata saved623095-commons.json','url':info['descriptionurl'],'details':info['extmetadata']['ImageDescription']['value']+'; YangMinHyuk/YangMinHyeok/양민혁 born2006-04-16SouthKorea Gangwon2024→SpursJan2025 matchesstablePL623095.'}])
        p.update(birth_date='2006-04-16',nationality='South Korea',license={'name':'CC BY-SA 4.0','url':'https://creativecommons.org/licenses/by-sa/4.0/','author':'Explicit','file_page':info['descriptionurl']},attribution='Explicit, Yang Min-hyuk atFCSeoulvsGangwon2024-06-26. CC BY-SA4.0 https://creativecommons.org/licenses/by-sa/4.0/ ; indicate portrait cropping and retain same license.');print(p['local_original_path'],p['size'],flush=True)
    except Exception as e:p['search_log'].append({'image':info['url'],'error':str(e)});print(str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='pages':
    targets=[('678552','https://www.eluniverso.com/deportes/futbol/quien-es-malcom-dacosta-la-joya-del-bournemouth-que-sorprendio-en-la-convocatoria-de-ecuador-nota/'),('678552','https://www.elcomercio.com/deportes/futbol/malcom-dacosta-primer-gol-bournemouth-premier-league/'),('574398','https://www.portsmouthfc.co.uk/teams/first-team/franco-umeh')]
    rows=b.rows()
    for sid,url in targets:
        p=next(p for p in rows if p['source_id']==sid)
        try:
            r=requests.get(url,headers={'User-Agent':'Mozilla/5.0'},timeout=25);r.raise_for_status();doc=r.text;(OUT/(sid+'-wave14-'+str(targets.index((sid,url)))+'.html')).write_text(doc,encoding='utf-8')
            imgs=b.candidates(doc,url,p['name']);print(sid,r.status_code,len(doc),imgs[:8],flush=True)
            p['search_log'].append({'profile':url,'observed_images':imgs[:8]})
        except Exception as e:p['search_log'].append({'profile':url,'error':str(e)});print(sid,str(e),flush=True)
    b.save(rows)
