"""Resume B quality source and independently inspect A source records."""
import json,sys,re,html,hashlib,unicodedata
from pathlib import Path
import portraits_b_20261009 as b
OUT=b.OUT
if sys.argv[1]=='malcom-dsports':
    import requests,io
    from PIL import Image
    rows=b.rows();p=next(x for x in rows if x['source_id']=='678552');source='https://www.directvsports.com/futbol/Quien-es-Malcom-Dacosta-la-joya-que-Ecuador-le-robo-a-Espana-y-juega-en-Inglaterra-20250428-0014.html';url='https://www.directvsports.com/__export/1745845649777/sites/dsports/img/2025/04/28/disexo_sin_txtulo_-_2025-04-28t100715_980.png_1991765689.png'
    try:
        r=requests.get(url,timeout=25);r.raise_for_status();raw=r.content;im=Image.open(io.BytesIO(raw));im.load();sha=hashlib.sha256(raw).hexdigest();f=OUT/'originals'/('p678552-'+sha[:10]+'.png');f.write_bytes(raw)
        q={'profile_url':source,'image_url':url,'local_original_path':str(f.resolve()),'format':im.format,'size':list(im.size),'sha256':sha,'identity_evidence':[{'source':'ActualreadDSports namedarticle/photo','details':'29April2025titleMalcomDacosta17yoBournemouthfirstpro; actualwebimage9altMalcomDacosta sameexactexportasset.'}],'status':'pending_visual_review'};p.setdefault('alternate_candidates',[]).append(q);print(q)
    except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e))
    b.save(rows);sys.exit(0)
if sys.argv[1]=='adopt-murray':
    rows=b.rows();p=next(x for x in rows if x['source_id']=='589117');q=next(x for x in p['alternate_candidates'] if x.get('sha256','').startswith('352f3b588c'))
    p.setdefault('superseded_candidates',[]).append({k:p.get(k)for k in ['profile_url','image_url','local_original_path','format','size','sha256','bytes','identity_evidence','license','visual_review']})
    for k in ['profile_url','image_url','local_original_path','format','size','sha256','bytes','identity_evidence']:p[k]=q.get(k)
    p['license']=None;p['attribution']='Burnley Football Club official article26February2024, ScotlandU19 photography; copyright remainswithpublisher, noopenlicenseasserted; originalURLretained.'
    p['identity_evidence'].append({'source':'Actualfullarticle andScotlandteamphoto caption + manual original review','url':p['profile_url'],'details':'Articleexplicit MurrayCampbell17yo StMirren→BurnleySeptember2023 andpicturedBACKLEFT inbothScotlandteamphotos. Teamoriginal p589117-bb96643926.jpg manuallyviewed: backleftnavy4fullfrontface, matchesnavy4foregroundhero subject withinthissameofficialevent/source. Originalhero1280x720 manualview plusparentindependentlyqualityapproved~140pxface/fullhair/neck. No crosssource numericIDidentity inference.'})
    p['crop_suggestion']='Parent proposed normalized [.545,.05,.13,.26] on1280x720: foregroundScotlandnavy4 head-neck, excludeTurkeywhite19left/back.'
    p['visual_review']={'date':'2026-10-09','method':'Individual heroandnamedteamphotofull originals actualview_image + parent independent hero review','notes':'ForegroundnavyScotland4, wholebrownhairwithtopmargin, clearfaceabout140px slightlydown/side, neckfull; excludeTurkey19whitebehind.'};p['status']='visually_verified_candidate';q['status']='adopted_visually_verified';q['visual_review']=p['visual_review']
    for alt in p['alternate_candidates']:
        if alt.get('sha256','').startswith('bb96643926'):alt['status']='identity_reference_verified';alt['visual_review']={'method':'Actualview_imageoriginal','notes':'NamedBACKLEFTMurray navynumber4 fullfrontface inScotlandteamphoto, sourcecaptionexplicitposition. Nativeface~70px notqualityreplacement.'}
        if alt.get('sha256','').startswith('af27ff8b53'):alt['status']='held_identity_review';alt['visual_review']={'method':'Actualview_imageoriginal','notes':'RightclaretBurnleyjumpingplayerfullhair butthisspecificactionsourcemaincaptionnotexplicitpersonposition, notselected.'}
    b.save(rows);print('Murray adopted officialScotlandhero');sys.exit(0)
if sys.argv[1]=='finn-evidence':
    evidence={'date':'2026-10-09','method':'B actual web.open article1254938 followed by click of observed image16; web imagefetch CacheMiss returned exacttargetURL; separate raworiginal download and manual view_image, not inferred from guessed ID','page_url':'https://armenpress.am/en/article/1254938','heading':'Armenia international Finn Geragusian signs first professional contract with Sunderland','published':'16:20, 7 July 2026','observed_body_facts':['Armenia internationalFinnGeragusian signedfirstprofessionalcontractwithSunderland, EnglishPremierLeagueclubannounced.','Striker13goals+3assistslastseason acrossSunderlandacademyteams;19goalcontributions2024/25.','QuotedSunderlandAcademyHeadJohnHewitson aboutFinnprogress overpastcoupleseasons.'],'image_link_number':16,'image_alt':'Armenia international Finn Geragusian signs first professional contract with Sunderland','observed_image_url':'https://armenpress.am/resized/480/storage/images/articles/2026/07/07/6Ph3PnrFqAiCCVqOCggUXIki43eGiZd4XcWREAPr.webp','original_image_url':'https://armenpress.am/storage/images/articles/2026/07/07/6Ph3PnrFqAiCCVqOCggUXIki43eGiZd4XcWREAPr.webp','original_sha256':'3e9728f782','visual':'Foreground single Sunderland redwhitekit, fullhair150+px margin, face/neckclear; backgroundnavyyellowplayernotcropped. Parentindependentlyviewed.'}
    (OUT/'610818-armenpress-observed.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf8');print('saved observed web evidence');sys.exit(0)
if sys.argv[1]=='murray-groups':
    import requests,io
    from PIL import Image
    rows=b.rows();p=next(x for x in rows if x['source_id']=='589117');doc=(OUT/'murray-burnley-scotland.html').read_text(encoding='utf8');tags=re.findall(r'<img\b[^>]+>',doc);selected=[]
    for tag in tags:
        a=dict(re.findall(r'([\w-]+)="([^"]*)"',tag))
        if a.get('alt','').startswith('CAMPBELL ON SCOTLAND DUTY') and a.get('src'):selected.append(html.unescape(a['src']).split('?')[0])
    for url in dict.fromkeys(selected):
        if any(x.get('image_url')==url for x in p.get('alternate_candidates',[])):continue
        try:
            rr=requests.get(url,timeout=25);rr.raise_for_status();raw=rr.content;im=Image.open(io.BytesIO(raw));im.load();sha=hashlib.sha256(raw).hexdigest();f=OUT/'originals'/('p589117-'+sha[:10]+'.jpg');f.write_bytes(raw)
            q={'profile_url':'https://www.burnleyfootballclub.com/media-article/campbell-on-scotland-duty-and-life-in-burnley','image_url':url,'local_original_path':str(f.resolve()),'format':im.format,'size':list(im.size),'sha256':sha,'identity_evidence':[{'source':'Officialcaption','details':'Samearticle says MurrayCampbell picturedbackleft inbothteamphotos. ActualimgaltCAMPBELL ON SCOTLAND DUTY AND LIFE IN BURNLEY.'}],'status':'pending_visual_review'};p.setdefault('alternate_candidates',[]).append(q);print(q,flush=True)
        except Exception as e:print(url,str(e),flush=True)
    b.save(rows);sys.exit(0)
if sys.argv[1]=='murray-body':
    doc=(OUT/'murray-burnley-scotland.html').read_text(encoding='utf8')
    for tag in re.findall(r'<img\b[^>]+>',doc)[:16]:
        attrs=dict(re.findall(r'([\w-]+)="([^"]*)"',tag));print(attrs.get('alt'),html.unescape(attrs.get('src','')),flush=True)
    sys.exit(0)
if sys.argv[1]=='cross-gzip':
    import gzip
    source=OUT.parent/'data'/'portrait-a-cross-source-pages';docs={f:gzip.decompress(f.read_bytes()).decode('utf8',errors='replace') for f in source.glob('*.gz')};m=json.loads((OUT/'cross-a/frozen-manifest.json').read_text(encoding='utf8'));out=[]
    for p in m:
        url=p['image_url'];asset=url.split('/')[-1].split('?')[0];tokens=[url,asset]+re.findall(r'[0-9a-f]{8}-[0-9a-f-]{27,}',url);hits=[]
        for f,doc in docs.items():
            doc=html.unescape(doc);token=next((v for v in tokens if len(v)>6 and v in doc),None)
            if token:
                at=doc.find(token);title=re.search('<title[^>]*>(.*?)</title>',doc,re.S)
                hits.append({'path':str(f.resolve()),'sha256':hashlib.sha256(f.read_bytes()).hexdigest(),'decoded_sha256':hashlib.sha256(gzip.decompress(f.read_bytes())).hexdigest(),'title':html.unescape(title.group(1)) if title else None,'asset':token,'snippet':doc[max(0,at-160):at+240],'name_present':b.norm(p['name']) in b.norm(re.sub('<[^>]+>',' ',doc))})
        out.append({'system_id':p['system_id'],'bindings':hits})
        if hits:print(p['name'],[(Path(x['path']).name,x['name_present'],x['title'])for x in hits],flush=True)
    (OUT/'cross-a/gzip-bindings.json').write_text(json.dumps(out,ensure_ascii=False,indent=2),encoding='utf8');sys.exit(0)
if sys.argv[1]=='murray-retry':
    import requests
    rows=b.rows();p=next(x for x in rows if x['source_id']=='589117');url='https://contentful-assets.yinzcam.com/images/pxdskn6sumdq/1mgbq6TkUEMs1bNnVWPyqx/ebc8e793dd4dbb4ab85a60e4160fac3a/abca3333-e34d-4652-82b2-9fb83ec09620.jpg'
    try:
        r=requests.get(url,timeout=35);r.raise_for_status();raw=r.content
        from PIL import Image
        import io
        im=Image.open(io.BytesIO(raw));im.load();sha=hashlib.sha256(raw).hexdigest();f=OUT/'originals'/('p589117-'+sha[:10]+'.jpg');f.write_bytes(raw)
        q={'profile_url':'https://www.burnleyfootballclub.com/media-article/campbell-on-scotland-duty-and-life-in-burnley','image_url':url,'local_original_path':str(f.resolve()),'size':list(im.size),'format':im.format,'sha256':sha,'identity_evidence':[{'source':'Official named caption','details':'Burnley2024-02-26 MurrayCampbell17yo StMirrenSeptember2023 signing, picturedbackleft inbothScotlandteamphotos; actual page retained murray-burnley-scotland.html.'}],'status':'pending_visual_review'};p.setdefault('alternate_candidates',[]).append(q);b.save(rows);print(q)
    except Exception as e:print(str(e))
    sys.exit(0)
if sys.argv[1]=='quality-images':
    rows=b.rows();p=next(x for x in rows if x['source_id']=='589117')
    targets=[('https://www.burnleyfootballclub.com/media-article/campbell-on-scotland-duty-and-life-in-burnley','https://contentful-assets.yinzcam.com/images/pxdskn6sumdq/1mgbq6TkUEMs1bNnVWPyqx/ebc8e793dd4dbb4ab85a60e4160fac3a/abca3333-e34d-4652-82b2-9fb83ec09620.jpg'),('https://www.chorleyfc.com/blogs/news/brandon-powell-and-murray-campbell-join-the-magpies-on-loan','https://www.chorleyfc.com/cdn/shop/articles/Brandon_Murray.png?v=1732550835')]
    for source,url in targets:
        q={'source_id':'589117'}
        try:b.download(q,source,url,[{'source':'Official player caption','url':source,'details':'Burnley named MurrayCampbell February2024 Scotland story says picturedbackleft inbothteamphotos; Chorley dualsigning photo requires individualpositionconfirmation before use.'}]);p.setdefault('alternate_candidates',[]).append(q);print(q,flush=True)
        except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e),flush=True)
    b.save(rows)
    url='https://publish.twitter.com/oembed?url=https%3A%2F%2Ftwitter.com%2Fafcb_academy%2Fstatus%2F1915383042559905981'
    try:
        raw=b.read(url);(OUT/'malcom-official-public-embed.json').write_bytes(raw);print('public tweetembed saved',flush=True)
    except Exception as e:print('public tweetembed',str(e),flush=True)
    sys.exit(0)
if sys.argv[1]=='quality-pages':
    sources={'murray-chorley':'https://www.chorleyfc.com/blogs/news/murray-campbell-returns-to-burnley','murray-burnley-scotland':'https://www.burnleyfootballclub.com/media-article/campbell-on-scotland-duty-and-life-in-burnley','malcom-africafoot':'https://africafoot.com/radar-actus-africafoot-fil-actus-du-25-avril-2025/','finn-armenpress':'https://armenpress.am/en/article/1254938'}
    for key,url in sources.items():
        try:
            raw=b.read(url);doc=raw.decode('utf8',errors='replace') if isinstance(raw,bytes) else raw
            (OUT/(key+'.html')).write_text(doc,encoding='utf8')
            urls=list(dict.fromkeys(re.findall(r'https?://[^\s\"<>]+',html.unescape(doc))))
            matches=[u for u in urls if any(w in u.lower() for w in ['murray','campbell','dacosta','afcb_academy','malcom']) or ('chorley' in key and any(s in u for s in ['cdn/shop/articles/','cdn.shopify.com/s/files/']))]
            print(key, matches[:20],flush=True)
        except Exception as e:print(key,str(e),flush=True)
    sys.exit(0)
if sys.argv[1]=='adopt-finn':
    rows=b.rows();p=next(x for x in rows if x['source_id']=='610818')
    q=next(x for x in p['alternate_candidates'] if x.get('sha256','').startswith('3e9728f782'))
    old={k:p.get(k) for k in ['profile_url','image_url','local_original_path','format','size','sha256','bytes','identity_evidence','license','visual_review']}
    p.setdefault('superseded_candidates',[]).append(old)
    for k in ['profile_url','image_url','local_original_path','format','size','sha256','bytes','identity_evidence']:
        p[k]=q.get(k)
    p['license']=None
    p['attribution']='ARMENPRESS Armenian News Agency, 7 July 2026, named Finn Geragusian/Sunderland article. Copyright retained; no open redistribution license asserted. Source article and raw image URL retained.'
    p['identity_evidence'].append({'source':'Independent web article/photo binding + visual review','url':p['profile_url'],'details':'Web article1254938 headline names Armenia international Finn Geragusian, Sunderland first professional contract, article image16 same exact asset key 6Ph3PnrFqAiCCVqOCggUXIki43eGiZd4XcWREAPr. Article quotes academy headJohn Hewitson and 13goals/3assists. Foreground sole clear Sunderland redwhite player; original2185x1457 manually view_image inspected; parent independently inspected and approved wholehair/neck/face quality. Generic/scarf alternative not adopted due unresolved likeness difference.'})
    p['visual_review']={'date':'2026-10-09','method':'Individual original view_image and parent independent original review','notes':'Foreground center Sunderland redwhite jersey running/smiling, whole lightbrown hair with150+px topmargin, clear face~200px andneck; exclude blurred navyyellow opponentbehind.'}
    q['status']='adopted_visually_verified';q['visual_review']=p['visual_review']
    for alt in p['alternate_candidates']:
        if alt.get('sha256','').startswith('e22708026b'):alt['status']='held_identity_review';alt['visual_review']={'date':'2026-10-09','method':'Individual view_image plus parent independent review','notes':'Fullhair scarf portrait but hair/facialhair appearance markedly differs from verifiedtraining andmatchreferences; no confident primary named asset binding, do not use.'}
    p['status']='visually_verified_candidate';b.save(rows);print('Finn adopted Armenpress full-hair match original')
    sys.exit(0)
if sys.argv[1]=='cross-public':
    import concurrent.futures
    dest=OUT/'cross-a'/'public-pages';dest.mkdir(exist_ok=True)
    records=json.loads((OUT/'cross-a/cache-bindings.json').read_text(encoding='utf-8'))
    missing=[r for r in records if not [x for x in r['cached_bindings'] if not Path(x['path']).name.startswith('pl-')]]
    def one(r):
        if '.pdf' in r['profile_url']:return {'system_id':r['system_id'],'skip':'PDF already retained by A; actual page59 to be independently viewed'}
        f=dest/(r['system_id'].replace(':','_')+'.html')
        try:
            raw=b.read(r['profile_url']);f.write_bytes(raw if isinstance(raw,bytes) else raw.encode())
            doc=f.read_text(encoding='utf8',errors='replace');asset=r['image_url'].split('/')[-1].split('?')[0];t=html.unescape(doc)
            uuids=re.findall(r'[0-9a-f]{8}-[0-9a-f-]{27,}',r['image_url']);tokens=[asset]+uuids
            hits=[v for v in tokens if len(v)>6 and v in t]
            if r['image_url'] in t:hits.append(r['image_url'])
            return {'system_id':r['system_id'],'path':str(f.resolve()),'sha256':hashlib.sha256(f.read_bytes()).hexdigest(),'name_present':b.norm(r['name']) in b.norm(re.sub('<[^>]+>',' ',t)),'asset_hits':hits,'bytes':len(raw)}
        except Exception as e:return {'system_id':r['system_id'],'error':str(e)}
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        out=list(pool.map(one,missing))
    (OUT/'cross-a/public-bindings.json').write_text(json.dumps(out,ensure_ascii=False,indent=2),encoding='utf8')
    for r in out:print(r,flush=True)
    sys.exit(0)
if sys.argv[1]=='finn':
    rows=b.rows();p=next(x for x in rows if x['source_id']=='610818')
    targets=[('https://sportaran.com/en/post/finn-geragusyan-podpisal-pervyj-professionalnyj-kontrakt-s-sanderlendom/','https://sportaran.com/media/photos/2026/0707/FinnAs.webp','Sportaran2026-07-07 namedFinnfirstprofessionalcontract Sunderland18yo Armenianforward photo exactwebimage1; matchesPL610818 club/fullname andFFAindependenttrainingphoto.'),('https://armenpress.am/en/article/1254938','https://armenpress.am/storage/images/articles/2026/07/07/6Ph3PnrFqAiCCVqOCggUXIki43eGiZd4XcWREAPr.webp','Armenpress2026-07-07 explicitnamedFinnSunderlandfirstpro originalstorage asset frompublishedresized480image. Article quotesofficialSunderlandannouncement.')]
    for source,url,ev in targets:
        q={'source_id':'610818'}
        try:b.download(q,source,url,[{'source':'Named clubannouncement in credible Armenianmedia','url':source,'details':ev}]);p.setdefault('alternate_candidates',[]).append(q);print(q['local_original_path'],q['size'],flush=True)
        except Exception as e:p['search_log'].append({'profile':source,'image':url,'error':str(e)});print(str(e),flush=True)
    b.save(rows)
elif sys.argv[1]=='cross-cache':
    a=OUT.parent/'portraits_a';d=json.loads((OUT/'cross-a/frozen-manifest.json').read_text(encoding='utf-8'));pages=list((a/'pages').glob('*.html'));docs={f:f.read_text(encoding='utf-8',errors='replace') for f in pages};doms={f:f.read_text(encoding='utf-8') for f in a.glob('*dom-evidence*.json')};records=[]
    for p in d:
        url=p['image_url'];asset=re.search(r'/([^/?]+)(?:\?|$)',url).group(1);tokens=[asset];uuid=re.findall(r'[0-9a-f]{8}-[0-9a-f-]{27,}',url)
        tokens+=uuid
        bindings=[]
        for f,doc in {**docs,**doms}.items():
            t=next((t for t in tokens if len(t)>10 and t in html.unescape(doc)),None)
            if t:
                title=re.search(r'<title[^>]*>(.*?)</title>',doc,re.S);at=doc.find(t);plain=re.sub('<[^>]+>',' ',doc);plain=html.unescape(plain)
                bindings.append({'path':str(f.resolve()),'sha256':hashlib.sha256(f.read_bytes()).hexdigest(),'title':html.unescape(title.group(1)) if title else None,'asset':t,'snippet':doc[max(0,at-160):at+280], 'name_present':b.norm(p['name']) in b.norm(plain)})
        r={'system_id':p['system_id'],'name':p['name'],'profile_url':p['profile_url'],'image_url':url,'identity_evidence':p['identity_evidence'],'public_identity':p.get('public_identity'),'cached_bindings':bindings};records.append(r)
        print(p['system_id'],p['name'],[(Path(x['path']).name,x['name_present'],x['title'])for x in bindings if not Path(x['path']).name.startswith('pl-')][:3])
    (OUT/'cross-a/cache-bindings.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf-8')
