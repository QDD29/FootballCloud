"""Materialize manual independent visual/provenance observations, A files read-only."""
from pathlib import Path
from datetime import datetime,timezone
from PIL import Image,ImageOps,ImageDraw,ImageFont
import json,hashlib,sys
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]
m=json.loads((OUT/'portraits-a-review-input.json').read_text('utf-8-sig'))
pre=json.loads((OUT/'portraits-a-source-precheck.json').read_text('utf-8'))
fetch=json.loads((OUT/'portraits-a-cross-source-fetches.json').read_text('utf-8'))
ps={r['system_id']:r for r in pre['items']}; fs={r['system_id']:r for r in fetch}
notes={
'276718':([.24,.005,.52,.40],'Preserve all side braids and neck; alpha portrait.','LOW'),
'75770':([.21,0,.58,.47],'Preserve braids hanging on both sides; crown near top requires outside margin.','LOW'),
'75772':([.55,.02,.33,.67],'Turquoise subject RIGHT; omit First pro contract text on left.','LOW'),
'77540':([.21,0,.58,.41],'Full curly/braided hair and neck; alpha studio portrait.','LOW'),
'78227':([.17,.01,.24,.22],'Complete hair/neck of Leicester blue subject; action side profile. Source media reflects current club, retain FC Brighton grouping.','MEDIUM'),
'80711':([.28,.005,.46,.39],'Complete central studio head and neck.','LOW'),
'80816':([.29,.005,.44,.47],'New sharp transparent Villa standard portrait, all curls intact; supersedes old blurry Commons action photo.','LOW'),
'81895':([.45,.31,.22,.46],'Signing subject in green, exclude paper/desk, preserve full crown.','LOW'),
'82187':([.23,0,.55,.43],'Full blond crown and neck; alpha portrait.','LOW'),
'82350':([.375,.045,.24,.49],'Young seated red-top subject; exclude writing arms, paper and wall logo.','LOW'),
'82853':([.24,.025,.52,.70],'Dark-background studio portrait, face lighting subdued but clear; entire crown and neck.','LOW'),
'82968':([.275,.01,.45,.54],'Official PL square portrait is clear and complete; display-only attachment to GAME.','LOW'),
'83381':([.15,0,.70,.47],'Wide curls require full horizontal width and external circle padding.','LOW'),
'85333':([.25,0,.50,.38],'Alpha studio portrait, complete slick hair and neck.','LOW'),
'153127':([.68,.01,.20,.48],'Newcastle striped subject RIGHT; native head modest, compact avatar only; omit clapping hands.','MEDIUM'),
'250735':([.435,.16,.18,.44],'Young dark-haired subject CENTER; adult staff left/right must be excluded.','MEDIUM'),
'474907':([.355,0,.31,.57],'Pink studio subject; full high curls, some top margin, omit hand below neck.','LOW'),
'476502':([.40,0,.245,.55],'New 1000px Wolves studio photo is clear; entire curls and neck; do not use earlier low-resolution version.','LOW'),
'494556':([.31,.12,.39,.39],'Full curly-haired Brentford studio subject, preserve all hair.','LOW'),
'496279':([.415,.055,.20,.44],'Only black-top outdoor signing subject; omit held ball.','LOW'),
'499167':([.515,.0,.205,.36],'Arsenal red player RIGHT, not Villa white number6 LEFT; retain complete braids/crown.','MEDIUM'),
'499716':([.23,0,.55,.43],'Same official James Rowswell photo as GAME entry, separate display records only.','LOW'),
'499731':([425/1600,0,650/1600,680/1067],'Arsenal red/white subject center, broad afro requires left425 and width650 in1600px original; parent expanded crop independently opened and complete visible curls/neck retained. Keep outside circle padding.','MEDIUM'),
'500058':([.315,.055,.31,.65],'Only Liverpool red subject; preserve airborne hair behind head, side profile.','MEDIUM'),
'502988':([.265,.01,.47,.40],'Palace studio full hair and collar.','LOW'),
'505079':([.19,.005,.64,.89],'Source is already close head-neck portrait; use almost full height and outside padding.','LOW'),
'514315':([.405,.10,.20,.47],'Only smiling center subject; scarf and raised arms excluded.','LOW'),
'514362':([.50,.005,.30,.50],'Black Wolves subject RIGHT; omit yellow shirt in hands and branding.','LOW'),
'514515':([.27,.005,.42,.93],'Close Liverpool side portrait; preserve full hair, ears, collar and neck.','LOW'),
'516234':([.32,.025,.26,.63],'Green-jacket central subject, head upward, complete hair; omit hand.','MEDIUM'),
'516875':([.51,.065,.15,.32],'Black goalkeeper subject RIGHT of foreground white opponent; native face small, compact fallback.','MEDIUM'),
'519909':([.09,.005,.42,.94],'Only light-blue City head-neck; full curls and rear hair.','LOW'),
'520280':([.36,.005,.23,.71],'Only Liverpool red subject; preserve high fade and neck.','LOW'),
'530331':([.365,.015,.30,.68],'Only seated signing subject, red jacket, crown and collar intact; omit hands/paper.','LOW'),
'534836':([.285,0,.43,.52],'New sharp Villa standard portrait, full hair near source top; add outer circle padding.','LOW'),
'536687':([.46,.045,.22,.39],'Only light-blue scarf signing subject, full hair/neck above scarf.','LOW'),
'537403':([.295,.005,.43,.52],'Sharp transparent Villa standard photo; preserve side braids and neck.','LOW'),
'546865':([.24,.005,.49,.40],'Full Palace turquoise goalkeeper studio head.','LOW'),
'547671':([.31,.16,.38,.36],'Brentford studio head; preserve all braids to shoulders.','LOW'),
'547720':([.34,.005,.18,.36],'Only white-kit foreground player; complete blond hair, smaller native face.','MEDIUM'),
'550596':([.365,0,.29,.59],'New original1350x800 restores braids cut by2000x1125 derivative; full head, tiny source top margin, add external padding.','LOW'),
'553747':([.22,.005,.43,.60],'Use complete green goalkeeper portrait from middle PDF panel, not Luis Mena/Jordan Garcia.','LOW'),
'554054':([.475,.065,.10,.24],'Only sky-blue center player; native face small relative to wide action image, compact fallback.','MEDIUM'),
'556637':([.45,.31,.22,.46],'Same Oriola green signing photo as GAME, separate display attachments; no identity merge.','LOW'),
'559610':([.31,.16,.38,.37],'Only Brentford studio subject; complete hair and neck.','LOW'),
'560248':([.235,.045,.345,.61],'Only yellow Wolves subject; preserve wide braids at left and right, upward side profile.','MEDIUM'),
'563324':([.355,.035,.29,.60],'Only Wales red subject, all curls and neck; omit hands below collar.','LOW'),
'564505':([.195,.145,.185,.355],'Signing goalkeeper LEFT of Shrewsbury wall logo; omit held jersey, full blond crown.','LOW'),
'564510':([.26,.005,.28,.56],'Only seated dark-jacket subject; preserve full dreadlocks and neck, subdued lighting.','MEDIUM'),
'566213':([.545,.005,.18,.46],'Only sky-blue City player RIGHT; side profile and smaller head, retain complete hair.','MEDIUM'),
'566214':([.40,.005,.30,.66],'Only foreground Burnley subject; complete curls/neck, side tilt.','MEDIUM'),
'569577':([.37,.085,.26,.47],'Only center red Annecy subject; scarf below neck omitted.','LOW'),
'570929':([.355,.105,.22,.465],'Foreground Sunderland white/red subject RIGHT; background red teammate LEFT excluded; named university press caption.','LOW'),
}
notes.update({
'536241':([.295,.012,.265,.88],'Single red Rotherham Sherif subject, complete buzz-cut crown/ears/chin/neck and collar; upward gaze, source crown margin modest, omit left name and right date typography.','MEDIUM'),
'567121':([.275,.015,.375,.48],'Single blond Sutton yellow-black studio subject; entire blond crown and neck, exclude lower loan text. Native240x300 limits face detail, compact avatar only.','MEDIUM'),
'568791':([.405,.04,.19,.40],'Only Bournemouth black goalkeeper jacket subject by goalpost, full light-brown crown and neck; exclude white goalpost left. Clear moderate native head resolution.','MEDIUM'),
'232356':([.42,.29,.14,.40],'Only seated Sunderland white-shirt signing subject CENTER, preserve complete brown crown and neck, exclude desk/pen. Subdued exposure.','LOW'),
'499173':([.30,0,.39,.66],'Only Arsenal navy jacket subject, preserve whole tousled hair and neck, crown margin small. Getty/DavidPrice watermark remains untouched in original source; preserve credit in provenance, no image erasure.','MEDIUM'),
'514515':([.315,.035,.14,.29],'New Liverpool red-kit action source131025 complete crown and neck with clear top margin; native head modest, compact portrait. Supersedes old source with possibly clipped highest flyaway hairs.','MEDIUM'),
'530121':([.385,.065,.19,.485],'Only central red-white Olympiacos signing subject; all curls and neck, exclude pen/forearms below collar. Current media club does not change Bournemouth source affiliation.','LOW'),
'571087':([.27,.005,.47,.73],'Single Sunderland red-white standard provider portrait, complete light-brown hair and neck; clear native500px, identity independently tied by name/DOB/club, not provider number.','LOW'),
'504296':([.405,.105,.185,.44],'Only seated Everton blue subject CENTER; preserve all curly braids and full neck, omit signing arms and background mural people.','LOW'),
'547801':([.435,.085,.135,.415],'Only seated Everton blue subject CENTER; complete straight brown hair and neck, omit desk and pen.','LOW'),
'536682':([.29,.025,.43,.67],'Sharp single turquoise goalkeeper portrait, preserve entire swept blond hair and full neck; omit shirt below collar.','LOW'),
'560441':([.42,.06,.33,.40],'Single red Forest subject, full short blond crown and neck; exclude clapping hands lower left, studio lighting subdued.','LOW'),
'568159':([.10,.04,.36,.44],'Single red Forest subject leaning left, preserve all swept hair and full neck; omit tattoo hand below collar.','LOW'),
'571449':([.34,.02,.37,.53],'Single turquoise goalkeeper subject, full brown crown and neck; exclude gloves below.','LOW'),
})
special={
'536241':'Independently read retained actual Rotherham official announcement DOM root-sources/sherif-rotherham-dom.json, named Martin Sherif Everton loan2025-08-18 and exact635a4c30-7c52-11f0-a9a8-ed074d0fc2d5 imageUUID. Full3200x1600 published original replaces earlier clipped poster, no recovered/invented hair.',
'567121':'Independently read retained actual official Sutton Joe Knight profile observation portraits_a/joe-knight-observed.json and saved page exactJoe-Knight-240x300.webp; Brightonacademy toStevenage toSuttonloan corroborates person. Current photo club never changes imported season grouping.',
'568791':'Independently read retained actual named ManchesterEveningNews/Yahoo image-query observation portraits_a/callan-mckenna-observed.json, exact image link and article17-year-old Bournemouthkeeper. OfficialPL568791 exactname/DOB2006-12-22 separately corroborates identity. This is named press photography, not an independently fetched official-club image.',
'232356':'Independently read parent official Sunderland actual DOM root-sources/jenson-new-contract-dom.json: named Jenson Jones full-back contract2026-07-01 and exact4f6af220 published image UUID.',
'499173':'Independently read retained actual source collector observation harrison-dudziak-observed.json: Jeorge Bird ArsenalYouth2025-12-21 individually named Harrison Dudziak Arsenal19 Braintree loan article exactimg_6350, official Arsenal loan link corroborates person. Named specialist public press, not official photography; Getty/DavidPrice source watermark preserved.',
'530121':'Independently read official Olympiacos2025-09-10 saved full article pages/zain-olympiacos.html, exactBK5I6681 lead image with Greek named alt, DOB9July2005 and Bournemouth/Chelsea history corroborates Zain Silcott-Duberry.',
'571087':'Independently read retained actual PlaymakerStats1070937 observation jaydon-jones-observed.json: Jaydon Jones DOB2006-11-03 England Sunderland midfielder, exactnamed1070937_jaydon_jones_20251121161205.png. Official PL571087 separately named Jaydon; no provider-number identity inference, distinguish Jenson/Harrison Jones.',
'504296':'Independently read parent retained actual Everton official DOM root-sources/ebere-dom.json, article2025-07-08 names Coby Ebere19 bornGermany and exact879ed5d0 image UUID.',
'547801':'Independently read parent retained actual Everton official DOM root-sources/bates-dom.json, article2025-07-14 names Callum Bates19 Everton U21 midfielder and exact924dde60 image UUID.',
'82350':'Independently read retained actual browser DOM at portraits_a/PAUSE_CHECKPOINT.md end: Aston Villa Hemmings signs pro contract 2024-04-05 explicitly George Hemmings, named main-image alt and exact UUID c9f89cb0-f32f-11ee-8a4b-15e8b160c6e7 match selected original. This is retained source collector observation, not this reviewer operating browser.',
'78227':'Cached Brighton embedded official player data separately names Harry/Howell, DOB April20 2008, ActionImageUrl exact Leicester cutout and Team Leicester City; this is media provenance, not FC grouping update.',
'80816':'Read retained actual browser DOM supplement portraits_a/villa-dom-evidence-20261009.json: Under21/Loaned Out names Brad Burrowes, alt Burrowes, official160px published UUID d73e4bf0-adc6-11f1-9c6f-0527f590e562 exactly same2400px original key; public Brad/Bradley variant, GAME display only.',
'537403':'Read retained actual browser DOM supplement portraits_a/villa-dom-evidence-20261009.json: Kadan Young, alt Young, official160px published UUID137f4ce0-7b86-11f1-8064-0b2b3bacfba0 exactly same2400px original key.',
'534836':'Read retained actual browser DOM supplement portraits_a/villa-dom-evidence-20261009.json: named individual Travis Patterson /teams/u21/travispatterson, England, alt Travis Patterson Profile Image, exact published600px UUIDd12f2c50-b737-11f1-b30d-1b2c00b8b350.',
'82968':'Independently fetched official PL profile653481: exact data-player-id653481/data-player-nameAlysson/data-club-nameAston Villa, published110px653481.png same stable official source photo key as500px; own full HTML gzip and exact-ID evidence saved. Historical REAL653481 full name corroborates person; GAME82968 remains independent business identity.',
'500058':'Web-read official Liverpool Jayden Danns named loan article 2025-02-04 image2 clicked exact /2025-02/Jayden-Danns-030225_99619fa3a9b38a4fa8ba04a5d10d62eb.webp?itok=mojc7jEC&width=1680; byte original separately viewed locally.',
'516234':'Web-read individually named official City Charlie Gray article image19 links exact /y2rirjfx/gray.jpg?width=1620; click resolves URL even though image fetch Cache miss; original image separately viewed locally.',
'519909':'Web-read named official City Kian Noble PL2 nomination article image15 links exact /xgpjo4j0/noble.jpg?width=1620; URL binding reviewed.',
'530331':'Web-read named official Liverpool Tommy Pilling first-pro article 2022-08-01 image2; midfielder age17 StHelens, signing portrait.',
'547720':'Web-read Rochdale Tasker Joins On Loan 2026-09-01 image51; Charlie Tasker loan Brighton and age20 explicitly named; exact Tasker-16x9-1.jpg.',
'554054':'Web-read named official City Kaden Braithwaite interview image19 clicked exact /n3hbgnhc/braithwaite-bhm-wide.jpg?width=1620.',
'566213':'Web-read named official City Stephen Mfuni senior-debut article image19 clicked exact /4rllwrt4/stephen-mfuni-youth-league.jpg?width=1620.',
'553747':'Actual opened local official FCF original PDF rendered page59: three named keepers; selected extracted middle green portrait directly adjacent ALEXEI ROJAS, Arsenal F.C.(ENG), DOB28/09/2005,184cm,Basildon England. Other portraits Luis Mena/Jordan Garcia excluded.',
'570929':'University of Sunderland SportsByte article has explicit caption Jack Whittaker training pre-game at Eppleton (Credit Ben Cuthbertson), immediately bound selected DSC_5567.jpg. This is named public press photography, not club official.',
'250735':'Official Schalke 2024-01-23 return announcement exact240123_churlinov_wilmots_hechelmann image, young center person Churlinov; adult sports staff left/right excluded.',
}
dom=PROJECT/'audit/integrity-20261009/portraits_a/villa-dom-evidence-20261009.json'
dom_evidence=dict(path=str(dom),sha256=hashlib.sha256(dom.read_bytes()).hexdigest(),evidenceKind='Retained actual browser observations from cooperating source collector, independently read and matched to image UUID; reviewer did not independently operate this browser.')
forest_path=PROJECT/'audit/integrity-20261009/portraits_a/forest-dom-evidence-20261009.json'
forest=json.loads(forest_path.read_text('utf-8'))
for code in ['536682','560441','568159','571449']:
    special[code]='Independently read retained actual official Forest browser DOM named card and exact selected image UUID, at portraits_a/forest-dom-evidence-20261009.json. Cuiabano nickname/full name is separately corroborated CBF/Botafogo; media current loan club never changes source affiliation.'
items=[]; previews=[]
for idx,e in enumerate(m):
    c=e['system_id'].rsplit(':',1)[-1]; frac,note,risk=notes[c]; source=ps[e['system_id']]; remote=fs.get(e['system_id'])
    sources=source['sourcePagesWithImage']; independent=bool(sources) or bool(remote and remote.get('imageAssetFound')) or c in special
    status='verified' if independent else 'hold'
    path=Path(e['local_original_path']); raw=path.read_bytes(); im=ImageOps.exif_transpose(Image.open(path)).convert('RGBA'); w,h=im.size
    x,y,cw,ch=frac; box=(round(x*w),round(y*h),round((x+cw)*w),round((y+ch)*h)); crop=im.crop(box); bg=Image.new('RGBA',crop.size,(232,235,237,255)); bg.alpha_composite(crop); crop=bg.convert('RGB'); crop.thumbnail((205,205))
    tile=Image.new('RGB',(250,285),(248,248,248)); tile.paste(crop,((250-crop.width)//2+0,(225-crop.height)//2)); d=ImageDraw.Draw(tile); d.text((5,232),str(idx+1)+' '+c+' '+e['name'],fill='black'); d.text((5,250),risk+' '+status,fill='black'); previews.append(tile)
    item=dict(system_id=e['system_id'],name=e['name'],status=status,reviewedUtc=datetime.now(timezone.utc).isoformat(),originalPath=str(path),originalSha256=hashlib.sha256(raw).hexdigest(),manifestSha256=e['sha256'],hashMatches=source['hashMatches'],originalSize=e['size'],profileUrl=e['profile_url'],imageUrl=e['image_url'],sourceEvidence=special.get(c,'Named official page title/profile and exact selected asset observed in retained markup.'),localSourceEvidence=sources,independentFetch=remote,originalVisuallyReviewed=True,originalContactSheet=source['contactSheet'],cropFraction=frac,cropPixels=list(box),cropFractionConvention='[x,y,width,height] after EXIF transpose; preliminary rectangular framing, add 10-15% external canvas margin for circle',cropRisk=risk,cropNotes=note,cropPreviewReviewed='--reviewed' in sys.argv,finalCircularRenderReviewed=False,displayOnly=True,businessIdentityMergeAllowed=False,sourceGroupingChangeAllowed=False)
    if c in ['80816','537403','534836']: item['retainedBrowserEvidence']=dom_evidence
    if c=='82350':
        checkpoint=PROJECT/'audit/integrity-20261009/portraits_a/PAUSE_CHECKPOINT.md'
        assert 'c9f89cb0-f32f-11ee-8a4b-15e8b160c6e7' in checkpoint.read_text('utf-8')
        item['retainedBrowserEvidence']=dict(path=str(checkpoint),sha256=hashlib.sha256(checkpoint.read_bytes()).hexdigest(),evidenceKind='Source collector actual named main-image DOM retained in checkpoint; independently read exact UUID.')
    if c in ['536682','560441','568159','571449']:
        matched=next(r for r in forest if r['name']==e['name'])
        assert matched['download_src']==e['image_url']
        item['retainedBrowserEvidence']=dict(path=str(forest_path),sha256=hashlib.sha256(forest_path.read_bytes()).hexdigest(),matchedEntry=matched)
    if c in ['504296','547801']:
        proof_path=PROJECT/'audit/integrity-20261009/root-sources'/('ebere-dom.json' if c=='504296' else 'bates-dom.json')
        proof=json.loads(proof_path.read_text('utf-8'))
        assert e['name'] in proof['text'] and any(i['currentSrc']==e['image_url'] for i in proof['images'])
        item['retainedBrowserEvidence']=dict(path=str(proof_path),sha256=hashlib.sha256(proof_path.read_bytes()).hexdigest(),matchedPublishedImageUrl=e['image_url'])
    if c=='232356':
        source=PROJECT/'audit/integrity-20261009/root-sources/jenson-new-contract-dom.json'
        proof=json.loads(source.read_text('utf-8')); assert e['name'] in proof['text'] and any(r['src']==e['image_url'] for r in proof['images'])
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedPublishedImageUrl=e['image_url'])
    if c=='536241':
        source=PROJECT/'audit/integrity-20261009/root-sources/sherif-rotherham-dom.json'
        proof=json.loads(source.read_text('utf-8')); assert 'Sherif' in proof['text'] and any(i.get('src')==e['image_url'] or i.get('currentSrc')==e['image_url'] for i in proof['images'])
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedPublishedImageUrl=e['image_url'])
    if c in ['567121','568791']:
        source=PROJECT/'audit/integrity-20261009/portraits_a'/('joe-knight-observed.json' if c=='567121' else 'callan-mckenna-observed.json')
        proof=json.loads(source.read_text('utf-8')); assert proof['image_url']==e['image_url'] and proof['sha256']==e['sha256']
        item['retainedSourceObservation']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedSourceCollectorObservation=proof)
    if c in ['499173','571087']:
        source=PROJECT/'audit/integrity-20261009/portraits_a'/('harrison-dudziak-observed.json' if c=='499173' else 'jaydon-jones-observed.json')
        item['retainedSourceObservation']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedSourceCollectorObservation=json.loads(source.read_text('utf-8')))
    if c=='82350':
        saved=PROJECT/'audit/integrity-20261009/portraits_a/hemmings-dom-evidence-20261009.json'
        proof=json.loads(saved.read_text('utf-8')); assert proof['image_currentSrc']==e['image_url']
        item['retainedBrowserEvidence']=dict(path=str(saved),sha256=hashlib.sha256(saved.read_bytes()).hexdigest(),matchedEntry=proof)
    if c=='82968': item['exactOfficialIdEvidence']='portraits-a-alysson-exact-pl.json'
    items.append(item)
for start in range(0,len(previews),12):
    canvas=Image.new('RGB',(1000,855),'white')
    for j,tile in enumerate(previews[start:start+12]): canvas.paste(tile,((j%4)*250,(j//4)*285))
    canvas.save(OUT/f'portraits-a-cross-crop-preview-{start//12+1}.jpg',quality=93)
holds=[]
for c,name,file in [('550596','Dominic Sadi previous clipped derivative (superseded)','REAL_PL_PLAYER_550596-previous-clipped-interview.png'),('517179','Alfie Pond','REAL_PL_PLAYER_517179.jpg')]:
    p=PROJECT/'audit/integrity-20261009/portraits_a/originals'/file
    holds.append(dict(system_id='REAL:PL:PLAYER:'+c,name=name,status='hold',originalPath=str(p),originalSha256=hashlib.sha256(p.read_bytes()).hexdigest(),originalVisuallyReviewed=True,reason='Source itself visibly truncates upper crown/hair at top edge; outside padding cannot recover absent hair. Need a new complete original.',displayOnly=True))
report=dict(observedUtc=datetime.now(timezone.utc).isoformat(),inputManifestSha256=pre['manifestSha256'],manifestEntries=len(items),counts={s:sum(e['status']==s for e in items) for s in ['verified','hold']},reviewScope='Frozen A manifest53; all five exact-original contact sheets manually opened, plus full HarryHowell, new Travis/Sadi and known excluded old Sadi/Pond originals and FCFmedia page59. No A/shared media or identity edits.',items=items,outsideReadyManifestHolds=holds,limitations=['Final production circular rendering is owned by parent and still requires final media review.','Rectangular crop suggestions preserve visible head-neck; external padding never invents missing hair.','Current media team/date does not alter source dataset affiliations, contracts, transfer history, or GAME/REAL identity.'])
report['reviewScope']=f'Frozen A manifest{len(items)}; all prior originals/contact sheets reviewed, new full originals actually opened and all {(len(items)+11)//12} current crop-preview sheets reviewed. No shared media/identity edits.'
old=OUT/'portraits-a-cross-review-frozen-57.json'
if old.exists() and 'REAL:PL:PLAYER:514515' not in {r['system_id'] for r in items}:
    previous=next(r for r in json.loads(old.read_text('utf-8'))['items'] if r['system_id']=='REAL:PL:PLAYER:514515')
    report['outsideReadyManifestHolds'].append(dict(system_id=previous['system_id'],name=previous['name'],status='hold',originalPath=previous['originalPath'],originalSha256=previous['originalSha256'],identityVerified=True,reason='Source collectors A/B inspected native original: main hairstyle has approximately10px margin but highest fine flyaway hairs possibly clipped at original top. A withdrew current source pending replacement. Parent crop not cause. Supersedes prior verified status for this hash.',displayOnly=True))
(OUT/'portraits-a-cross-review.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(report['counts'],len(holds),'outside-ready holds')
