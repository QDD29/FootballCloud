"""Materialize manually inspected identity/crop findings; never edits B or media."""
from pathlib import Path
from datetime import datetime,timezone
from PIL import Image,ImageOps,ImageDraw,ImageFont
import json,hashlib,gzip,html,re,sys
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]; B=PROJECT/'audit/integrity-20261009/portraits_b'
reviewed={}
# Incremental precheck files share a count suffix; retain already inspected
# rows from immutable frozen reviews when a same-count replacement overwrites it.
for path in [*sorted(OUT.glob('portraits-b-cross-review-frozen-*.json')),OUT/'portraits-b-cross-review.json']:
    for r in json.loads(path.read_text('utf-8')).get('entries',[]):
        reviewed[(r['system_id'],r['sha256'])]=dict(system_id=r['system_id'],actualSha256=r['sha256'],hashMatches=r['sha256Verified'],contactSheet=r['originalContactSheet'],exifOrientation=r['exifOrientation'],localPages=r['localSourceEvidence'])
for path in [OUT/'portraits-b-source-precheck.json',*sorted(OUT.glob('portraits-b-source-precheck-*.json'))]:
    for r in json.loads(path.read_text(encoding='utf-8'))['items']: reviewed[(r['system_id'],r['actualSha256'])]=r
current_raw=(B/'ready-manifest.json').read_bytes(); manifest=json.loads(current_raw)
notes={
'576323':([.48,.02,.28,.48],'Foreground curly-haired light-blue player; exclude blurred left teammate.','LOW','Named Burnley Adewumi loan article directly contains selected image.'),
'576756':([.27,.04,.52,.46],'Normalize EXIF orientation 6 before crop; jacket covers lower neck naturally.','LOW','Named Commons original and extracted-file relationship; photographer Be Speelman, CC BY-SA 4.0, Netherlands U19 photograph 2024-11-16.'),
'576980':([.425,.075,.17,.33],'Seated signing subject; head relatively small in 1200px image, avoid large enlargement.','MEDIUM','Palace Zach Marsh contract article directly contains image.'),
'577722':([.265,.07,.14,.21],'Liverpool red-kit subject LEFT; white number 5 is opponent. Native face about 70px; retain as compact fallback, seek closer portrait for large cards.','MEDIUM','Fetched named Liverpool Academy Carter Pinnington article contains exact photo asset.'),
'578512':([.28,0,.44,1],'Original already ends at collar; preserve entire vertical extent and add outside margin for circular frame.','MEDIUM','NUFC named Miodrag Pivas U21 profile contains selected photo.'),
'579075':([.58,.27,.15,.23],'Foreground yellow Palace number25; exclude Forest red players. Existing Arsenal-opposition text is a documentation error. Action face relatively small.','MEDIUM','Official Palace Asher Agbinone documentary article inline image4 resolves selected asset47aba; article identifies debut at Nottingham Forest.'),
'580921':([.365,0,.205,.43],'Single sky-blue City player, side profile; retain all braided hair behind head.','MEDIUM','Official City Reigan Heskey article image19 resolves exact reigan-heskey-united asset; text distinguishes older brother Jaden.'),
'587178':([.34,.04,.4,.29],'428x708 source, side profile and modest face resolution; compact fallback, seek clearer front portrait.','MEDIUM','Commons caption explicitly names Yasin Ozcan at Anderlecht 2025; official Anderlecht 2025-08-02 loan announcement bridges Aston Villa to Anderlecht.'),
'587433':([.465,.035,.205,.33],'Only young central subject; pointing hand can overlap lower-left crop, keep neck and omit as much hand as possible.','MEDIUM','Named Brentford Conor McManus B-team signing article contains exact photo.'),
'588793':([.32,.02,.35,.44],'Single studio subject; preserve upper hair and collar, neutral background.','LOW','Grimsby official Maldini Kacurri profile contains selected portrait; source Arsenal observation remains unchanged.'),
'588796':([.14,.025,.72,.46],'Use complete portrait_1080_1920 alpha source; avoid older OG cropped forehead variant.','LOW','Named Arsenal Ismeal Kabia official profile binds exact complete portrait asset.'),
'589100':([.45,.015,.20,.36],'Only young central subject; exclude held jersey and hands below collar.','LOW','Brighton named Jacob Slater signing article binds selected photo.'),
'589121':([.42,.02,.40,.40],'Only signing subject; exclude held orange jersey, retain head-neck.','LOW','South Shields official Ethan Sutherland signing article binds image; Fulham source roster corroborates person history.'),
'590014':([.245,.005,.53,.42],'Official studio portrait with full top; preserve shoulder edges only as needed.','LOW','Fresh official Palace Rio Cardines profile contains exact asset and named image alt.'),
'590035':([.12,.01,.59,.42],'Preserve long braids to shoulder and slight side profile; background may remain.','LOW','Commons API extmetadata directly names Yusuf Akhamrich after Leyton Orient/Royal Antwerp match 2026-08-02; Spurs official 2026-07-11 loan announcement corroborates Leyton Orient.'),
'590760':([.42,.02,.19,.36],'Seated contract subject; preserve head-neck and exclude desk/shirt.','LOW','Official Bournemouth Daniel Adu-Adjei contract article contains selected photo.'),
'591384':([.28,.025,.48,.36],'Single full studio head, modest top margin.','LOW','Fresh named Palace George King profile binds exact image asset.'),
'591385':([.24,.055,.54,.735],'Preserve braids on both sides and neck; complete Fulham portrait.','LOW','Official Fulham Samuel Amissah profile directly contains portrait.'),
'595480':([.415,0,.245,.49],'Young center subject holding cap; adults left/right excluded. Moderate native head resolution.','MEDIUM','Official City scholarship gallery has explicitly named FLOYD SAMBA caption and exact linked image28.'),
'596054':([.55,.02,.30,.52],'Single turquoise Wolves subject on right; exclude text overlay at left.','LOW','Named official Wolves Tom Edozie first-contract article contains selected image.'),
'604988':([.37,0,.29,.56],'Long-haired Brighton warmup subject center; exclude teammate at right and background.','LOW','Named official Brighton Freddie Simmonds article contains image.'),
'605319':([.38,.025,.225,.41],'Only black Wolves top subject; preserve crown and neck.','LOW','Official Wolves scholars article image directly follows Luke Rawlings named subsection.'),
'613232':([.36,.07,.30,.48],'Use full Scotland studio source, not earlier tight forehead crop.','LOW','Scottish FA named James Wilson profile binds asset; DOB2007-03-06 distinguishes older namesake.'),
'616059':([.18,.035,.65,.43],'Complete Arsenal yellow goalkeeper portrait; preserve crown and neck.','LOW','Arsenal named Jack Porter profile contains complete portrait_1080_1920 asset.'),
'616068':([.15,.035,.70,.45],'Complete Arsenal red portrait; crown and neck intact.','LOW','Arsenal named Ife Ibrahim profile contains complete portrait_1080_1920 asset.'),
'616074':([.15,.035,.70,.45],'Complete Arsenal red portrait; no forehead replacement needed.','LOW','Arsenal named Brando Bailey-Joseph profile contains complete portrait_1080_1920 asset.'),
'617719':([.40,.08,.28,.49],'Seated green Liverpool jacket subject; omit writing hands and paper.','LOW','Official Liverpool Kornel Misciur contract article binds selected uncropped 1920x1080 photo.'),
'619536':([.22,.10,.56,.71],'Complete blond studio head and neck; pad for circle rather than clipping hair.','LOW','Official Fulham Seth Ridgeon profile contains exact portrait.'),
'627550':([.425,.005,.235,.415],'Single turquoise goalkeeper signing subject; omit folded arms.','LOW','Named official Brighton Nils Ramming transfer article binds selected image.'),
'631106':([.25,.005,.54,.46],'Single studio subject with full curly hair, preserve upper margin.','LOW','Fresh official Palace Ben Casey profile binds named image and exact asset.'),
'643473':([.39,0,.24,.46],'Full blond crown and neck, slight profile; source has enough margin.','LOW','Named official West Ham Airidas Golambeckis article binds selected full original.'),
'645618':([.35,.12,.33,.21],'Native photo is visibly blurry even before magnification; replacement portrait required for head/neck presentation.','HIGH','Commons API caption names Bradley Burrowes, Leyton Orient/Aston Villa U21 on 2025-10-28; filename28012025 is inconsistent with caption/date, use metadata date.'),
'666607':([.44,.12,.22,.43],'Young seated subject to RIGHT of mannequin shirt; native face small, seek full unparameterized original for larger display.','MEDIUM','Official NUFC Sam Alabi first-contract article contains selected photo.'),
'672492':([.21,.005,.60,.47],'Preserve wide afro entirely; current page also has newer asset, do not mistake change for wrong person.','LOW','Web-read official Palace Joel Drakes-Thomas profile named image2 resolves exact selected59d7 asset; fresh HTML offers another named portrait.'),
'677945':([.36,.005,.30,.63],'Only young Liverpool red-kit subject; face/neck preserved, not older Swindon namesake.','LOW','Fresh Liverpool Academy Will Wright profile contains exact hero photo.'),
'685628':([.42,.035,.245,.44],'Only beige-shirt subject; profile and head complete, omit seated arms.','LOW','Fresh Wolves Jerome Abbey first-contract article binds selected image and distinguishes brothers Jed/Jez.'),
'718875':([.30,0,.41,.86],'Single Liverpool studio subject, very small source top margin; add external canvas margin for circular frame.','LOW','Official Liverpool Mor Talla Ndiaye Academy page contains exact hero; local import shortened Talla Ndiaye only, no FC link.'),
'580919':([.43,.16,.19,.40],'Foreground braided City subject, hand touching chin; other distant players excluded. Smaller native head.','MEDIUM','Official Tyrone Samba interview image21 exact dl408092-f asset; article distinguishes younger brother Floyd and father Chris.'),
'589507':([.44,.13,.18,.42],'Only seated stadium-stairs subject; retain full curly hair and neck, exclude hands.','LOW','Official Wolves Leon Chiwome contract page contains exact29383 image.'),
'608028':([.18,.015,.66,.48],'Complete Arsenal yellow portrait; use full portrait_1080_1920 rather than cropped OG.','LOW','Official Arsenal Khari Ranson profile contains exact complete portrait.'),
'616957':([.34,0,.32,.41],'Keep braids and neck; alpha source must be composited on intended background.','LOW','Fresh official West Ham Joshua Ajala profile contains named66 Ajala Profile Image exact asset and DOB2006-11-13.'),
'627888':([.43,0,.255,.56],'Only signing subject, dark-blue suit; full head/neck. Ready-manifest source URL/date must be corrected.','LOW','Actual photo josh-gracey-1.jpg directly follows Josh Gracey/Goalkeeper/Portadown/Glenavon subsection of official 2024-07-10 Wolves scholars article, not claimed2023 first-contract URL.'),
'640108':([.28,.01,.39,.60],'Back-facing NUFC shirt with left face profile; complete hair/neck but poor frontal representation, seek front portrait when available.','MEDIUM','Fresh NUFC Antonio Cordero profile contains selected exact Antonio_Cordero__Cadiz_ asset and DOB2006-11-14; nickname Antonito remains display-only.'),
}
notes.update({
'591894':([.12,.025,.46,.63],'Only official Forest red studio subject, complete afro crown and neck; slight tilted smile but clear600px portrait, no other subject.','LOW','Independently read parent actual official Forest Zyan Blake individual-profile DOM root-sources/zyan-dom.json: named ZYAN/Blake Age18, altZyan Blake Profile Image, exact6c1d5df0 published600px UUID.'),
'610818':([.365,.095,.13,.31],'New Armenpress Sunderland red-white foreground subject CENTER; complete tousled light-brown hair with generous source top margin and full neck. Exclude navy/yellow opponent behind RIGHT. Supersedes tiny-margin FFA photo.','LOW','Independently read retained source collector actual Armenpress web-open/click-image16 observation610818-armenpress-observed.json: named Finn Geragusian contract article2026-07-07 exact6Ph3PnrFqAiCCVqOCggUXIki43eGiZd4XcWREAPr asset. Reviewer independent GET failed10054; no independent successful page fetch claimed.'),
'589117':([.55,.045,.13,.275],'New official Burnley Scotland-duty hero subject navy number4 foreground RIGHT of Turkey white number19. Complete buzz-cut crown and neck with native head about140px; usable compact portrait, downward-looking face remains medium risk. Supersedes blurry Northern Premier League action source.','MEDIUM','Independently read retained official Burnley Scotland-duty article: exact selected hero asset and explicitly Murray pictured back left in both team photos; same navy4 subject. Group photograph actually opened to cross-check subject; retain REAL Burnley source affiliation.'),
'590040':([.23,.005,.43,.56],'Sharp Forest standard portrait, full swept hair and neck including rear strands.','LOW','Forest B TEAM named Jimmy Sinclair and exactUUID73100af0-a84f-11f1-8735-f5659f329ad4; source DOM supplement pending.'),
'623095':([.395,0,.29,.31],'Only white Gangwon foreground subject; complete parted hair and neck, opponent red blurred behind excluded.','LOW','Actual read623095-commons.json API extmetadata explicitly Yang Min-hyuk atFCSeoul/Gangwon2024-06-26, authorExplicit,CCBYSA4; YangMin-hyeok romanization stable Spurs source, no team rewrite.'),
'630668':([.50,.175,.23,.47],'Only Everton blue subject RIGHT; complete braids/full neck, omit walllogo and foldedarms.','LOW','Read root retained actual official Everton Olayiwola Signs First Professional Contract2026-01-14 DOM: fullnameMalik,17birthdaypriorweek. Root separately actually read currentSrc/srcset exactUUID8c1f87d0-f136-11f0-8365-6311baa98692; imageattrs not yet in retainedtext snapshot, typed primary observation distinguished.'),
'687076':([.315,.06,.38,.53],'Single Forest red studio head, entire crown and neck, subduedlighting.','LOW','Forest B TEAM LoanedOut explicitly Lamin Sillah/Gillingham and exactUUIDbe1db690-768d-11f0-b6cf-2ddef2f871f1; source DOM supplement pending.'),
'601956':([.43,.10,.18,.36],'Only Chelsea blue central subject; complete hair and neck, small native head in3618px source.','MEDIUM','Official Chelsea individually named Saheed Olagunju permanent Wolves transfer article binds exact editorial/news/2024/08/30/Saheed_Olagunju asset; Charlton Under12 history.'),
'618027':([.275,0,.45,.53],'New complete Villa standard portrait, sharp face/hair/neck; replaces old blurred Commons action candidate.','LOW','Villa Under21 dynamic named TJ Carroll /teams/u21/theodorecarroll, exactUUID9b52d8f0-ac5d-11f1-8c65-91934b47dba4; actualDOM supplement pending.'),
'658013':([.385,.115,.265,.26],'Poole red-kit subject RIGHT, blue player LEFT opponent; preserve complete crown and neck.','MEDIUM','IndependentGET official named Poole Town Charlie Stevens profile binds exact929A0453-e1744906440740.jpg; profile states Bournemouth work-experience/WalesU18 history, not older Plymouth namesake.'),
'577731':([.285,0,.43,.48],'New sharp complete Villa alpha portrait; same original UUID with2400px transform.','LOW','Villa dynamic Under21 Loaned Out named Ben Broggio and exact published9b5dae60-ac5d-11f1-b0ae-a512a187c0d9; source DOM supplement pending.'),
'606796':([.485,0,.12,.30],'Only gray-kit goalkeeper in center; modest native face but3828px source, full hair and neck.','LOW','Named NUFC Introducing Adam Harrison article JSON-LD/image alt Introducing Adam Harrison image binds exact original; DOB2006-10-20/Ponteland keeper.'),
'611926':([.255,.025,.30,.58],'Single blue HJK subject, preserve rear braids and full neck; side profile.','MEDIUM','Official HJK Amara Nallo loan-return article embedded GraphQL record binds named article featuredImage exact260930-Kiitos-Amara-16X9, Liverpool history age19.'),
'629068':([.435,0,.16,.43],'Only yellow NI number9 subject; full blond crown, pointing finger may enter side.','MEDIUM','Official IrishFA gallery image exact braiden-graham-pointing.png named alt/title and caption; native original1000x562 avoids croppedOG500x250.'),
'643000':([.325,0,.40,.54],'Sharp Villa goalkeeper standard portrait, full blond crown near top; external padding.','LOW','Villa named Rhys Oakley individualprofile and exact352eaa30-ac5e-11f1-9390-359356b14ce2 published image; dynamic DOM supplement pending.'),
'644593':([.345,.005,.235,.455],'Foreground claret subject LEFT; exclude blue-white background player RIGHT; modest750px source.','MEDIUM','Official Burnley exact-ID644593 Kian McMahon-Brown profile contains exactJR__25-08_-7 image as named loan feature.'),
'645551':([.13,0,.74,.51],'Complete Arsenal studio portrait, hair and neck intact; not earlier OG forehead cut.','LOW','Official Arsenal Ceadach ONeill profile binds exact77d340cd03b6-ceadach-oneill asset, full1080x1920 format.'),
'645618':([.29,.005,.44,.47],'New sharp transparent Villa standard portrait; all curls intact, replaces blurry Commons version.','LOW','A actual browser DOM evidence villa-dom-evidence-20261009.json: Brad Burrowes Under21 Loaned Out, alt Burrowes, exactUUIDd73e4bf0-adc6-11f1-9c6f-0527f590e562. Same bytes as A GAME80816 display asset, business identities remain separate.'),
'647960':([.425,.05,.22,.50],'Only dark training shirt center subject; exclude partial person at right and stand sign.','LOW','Official Burnley LOAN MOVE FOR PIMLOTT source featureImages title Pimlott Blackburn/description Pimlott in training kit exactasset; Oli/Oliver named19 leftback Harrogate.'),
'659290':([.32,.16,.32,.55],'Only red Annecy studio subject; preserve side braids and full neck, subdued lighting.','LOW','Official Annecy Mohamed Kone arrival article exactdsc07177 JSON-LD and lead photo; publicASEC DOB2007-07-03/AstonVilla history distinguish namesakes.'),
'664015':([.295,0,.44,.55],'Sharp Villa studio portrait, all hanging braids and neck intact.','LOW','Villa named Leon Routh individualprofile and exact9b6e9e50-ac5d-11f1-98e9-21a2832348dd image; dynamic DOM supplement pending.'),
'680832':([.625,0,.125,.40],'Spurs white/navy subject RIGHT; red10 on LEFT is opponent, native profile face small, compact fallback.','MEDIUM','Official Spurs Under18PLCup gallery exactimage18 directly followed caption Tye Hall in second-half action; exactplayer680832 source.'),
'704232':([.32,.025,.26,.65],'Only seated claret training subject; preserve complete light-blond crown and neck.','LOW','Official Burnley George Brierley profile embedded first-contract article asset title BRIERLEY EARNS FIRST PROFESSIONAL CONTRACT Image1 exact517e6b8d UUID.'),
'704962':([.285,.03,.21,.42],'Claret subject LEFT; full blond curly crown and neck, exclude reactiontext and clublogos RIGHT.','MEDIUM','Official Burnley Ellis Clark profile sourceData named ELLIS CLARK REACTION BURNLEY U21 V LEEDS UNITED U21 and featureImages/posterImages exact media_1xrrvby thumbnail; published2025-08-29.'),
})
notes.update({
'574398':([.395,.095,.12,.19],'Only central Palace red-blue subject; retain full swept dreadlocks and neck, exclude fluorescent opponents left/right. Native original4860px allows clear crop; side profile.','MEDIUM','Independently fetched Palace Franco Umeh departure announcement exact665343fb image; named2025-09-01 Portsmouth transfer identifies subject.'),
'577722':([.37,.08,.29,.80],'New Liverpool official close-up, complete buzz-cut head and neck; supersedes old tiny action face.','LOW','Independently fetched Liverpool Carter Pinnington joins West Bromwich Albion2026-06-18 named article, exact carter-pinnington-18062026-v2 asset.'),
'640108':([.445,.10,.20,.45],'New Cadiz front three-quarter smiling portrait, full brown crown and neck; exclude tattoo arm below collar. Supersedes back-facing NUFC photo.','LOW','Independently read retained official Cadiz individually named Antonito Cordero interview page640108-cadiz-2.html: exact selected2026/06/12/9e0b09ac image. NUFC named profile DOB2006-11-14 corroborates nickname/fullname; current media club does not change imported affiliation.'),
'678552':([.395,.065,.18,.255],'New1200px official Ecuador red/navy training subject CENTER, complete cornrow crown/rear braids and neck, clear native face about180px. Half-side profile, exclude blurred background people. Supersedes black-cap small-face photo.','MEDIUM','Independently read parent actual official AFCB Academy X post DOM root-sources/malcom-training-dom.json: named Malcom Dacosta Gonzalez invited senior Ecuador training2026-03-26, exactHEWD3qZXYAAaTE4 image. Existing ElUniverso DOB2008-04-17/Alicante/Bournemouth corroborates short importnameMalcomDaCosta; not older brotherMichael.'),
})
# Tight first-pass boxes corrected after actually viewing all 43 proposed crops.
for code,fraction in {
    '587433':[.34,.035,.34,.47], '590035':[0,0,1,.65], '587178':[.28,.035,.55,.41],
    '589121':[.39,.005,.46,.53], '589100':[.43,0,.27,.49], '616059':[.15,0,.71,.50],
    '616068':[.12,0,.76,.51], '616074':[.12,0,.76,.51], '619536':[.18,.035,.64,.83],
    '643473':[.34,0,.36,.56], '677945':[.30,0,.43,.73], '685628':[.39,.01,.39,.61],
    '588796':[.12,0,.76,.51], '627888':[.40,0,.31,.65], '616957':[.30,0,.40,.50],
    '608028':[.14,0,.74,.54], '617719':[.37,.035,.36,.60], '591385':[.20,.02,.63,.86],
    '666607':[.455,.13,.215,.43],
}.items():
    current=notes[code]; notes[code]=(fraction,*current[1:])
fetches={}
for path in sorted(OUT.glob('portraits-b-cross-review-frozen-*.json')):
    old=json.loads(path.read_text('utf-8'))
    for r in old.get('entries',[]):
        if r.get('independentFreshSourceFetch'): fetches[r['system_id']]=r['independentFreshSourceFetch']
for path in OUT.glob('portraits-b-cross-source-fetches*.json'):
    for r in json.loads(path.read_text(encoding='utf-8')): fetches[r['system_id']]=r
font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',16); cells=[]; output=[]
villa_file=PROJECT/'audit/integrity-20261009/portraits_a/villa-b-dom-evidence-20261009.json'
villa=json.loads(villa_file.read_text(encoding='utf-8'))['entries']
for row in manifest['entries']:
    code=row['source_id']; key=row['system_id']
    if (key,row['sha256']) not in reviewed or code not in notes: continue
    check=reviewed[(key,row['sha256'])]; fraction,risk,level,evidence=notes[code]
    assert check.get('actualSha256',row['sha256'])==row['sha256'], 'Source changed without new visual precheck: '+key
    im=ImageOps.exif_transpose(Image.open(row['local_original_path'])).convert('RGBA'); w,h=im.size
    x,y,cw,ch=fraction; box=[round(x*w),round(y*h),round((x+cw)*w),round((y+ch)*h)]
    crop=im.crop(box); native=crop.size; crop.thumbnail((246,236))
    canvas=Image.new('RGBA',crop.size,'white');canvas.alpha_composite(crop)
    cell=Image.new('RGB',(260,290),'#ededed');cell.paste(canvas.convert('RGB'),((260-crop.width)//2,(240-crop.height)//2)); d=ImageDraw.Draw(cell)
    d.text((6,247),code+' '+row['name'][:19],font=font,fill='black');d.text((6,269),level+' '+str(native),font=font,fill='black');cells.append(cell)
    status='verified'
    item=dict(system_id=key,name=row['name'],status=status,identityVerified=True,visualOriginalViewed=True,visualMethod='Independently viewed frozen original contact sheet; Bradley and Carter additionally opened full originals.',originalContactSheet=check['contactSheet'],local_original_path=row['local_original_path'],sha256=row['sha256'],sha256Verified=check['hashMatches'],sourceProfileUrl=row['profile_url'],sourceImageUrl=row['image_url'],identityEvidence=evidence,localSourceEvidence=check['localPages'],cropFraction=fraction,cropFractionFormat='[x,y,width,height], 0..1 of EXIF-transposed original',exifOrientation=check['exifOrientation'],normalizedOriginalSize=[w,h],approximateCropPixels=box,nativeCropSize=list(native),cropRisk=level,cropRiskDetails=risk,cropPreviewSheet='portraits-b-crop-preview-'+str((len(output))//12+1)+'.jpg',cropPreviewReviewed=False,businessIdentityEstablished=False,scope='Portrait display only; no FC/REAL identity mapping or historical team reassignment.')
    if code in ['590040','687076']:
        source=PROJECT/'audit/integrity-20261009/portraits_a/forest-dom-evidence-20261009.json'
        matched=next(r for r in json.loads(source.read_text('utf-8')) if r['name']==row['name'])
        imagekey=row['image_url'].rsplit('/',1)[-1].split('?')[0]
        assert matched['published_src'].endswith(imagekey)
        item['identityEvidence']='Independently read retained actual Forest browser DOM named card and exact selected image UUID match; source collector observation, reviewer did not operate browser.'
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedEntry=matched)
    if code=='630668':
        source=PROJECT/'audit/integrity-20261009/malik-official-image-attributes.json'
        proof=json.loads(source.read_text('utf-8'))
        assert proof['currentSrc']==row['image_url']
        item['identityEvidence']='Independently read retained official Everton named contract DOM text plus actual img alt/currentSrc/srcset attributes; exact8c1f87d0 UUID matches reviewed original. Birthday previous week turns17.'
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedImageAttributes=proof,namedTextPath=str(PROJECT/'audit/integrity-20261009/malik-official-dom.txt'))
    if code=='610818':
        source=B/'610818-armenpress-observed.json'
        text=source.read_text('utf-8')
        assert '6Ph3PnrFqAiCCVqOCggUXIki43eGiZd4XcWREAPr' in text
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),actualSourceCollectorObservation=json.loads(text),reviewerIndependentPageFetch='Failed10054 and web Cache miss; source collector retained actual primary observation independently read instead.')
    if code=='591894':
        source=PROJECT/'audit/integrity-20261009/root-sources/zyan-dom.json'
        proof=json.loads(source.read_text('utf-8'))
        assert 'ZYAN' in proof['text'] and 'Blake' in proof['text'] and any(i['src']==row['image_url'] for i in proof['images'])
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),matchedEntry=proof)
    if code=='678552':
        source=PROJECT/'audit/integrity-20261009/root-sources/malcom-training-dom.json'
        proof=json.loads(source.read_text('utf-8'))
        assert 'Malcom Dacosta Gonzalez' in proof['text'] and any('HEWD3qZXYAAaTE4' in r.get('src','') for r in proof['images'])
        assert 'HEWD3qZXYAAaTE4' in row['image_url']
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),namedPostText=proof['text'].split('22:47')[0],matchedImageKey='HEWD3qZXYAAaTE4')
    if code in ['577731','643000','664015','618027']:
        matched=next((r for r in villa if r['name']==row['name']),None)
        imagekey=row['image_url'].rsplit('/',1)[-1].split('?')[0]
        if not matched or not matched['published_src'].endswith(imagekey): raise ValueError('Unbound Villa image: '+code)
        item['identityEvidence']='Independently read source collector actual official Villa browser DOM snapshot, exact named card/profile and published image UUID match; display only.'
        item['retainedBrowserEvidence']=dict(path=str(villa_file),sha256=hashlib.sha256(villa_file.read_bytes()).hexdigest(),matchedEntry=matched,evidenceKind='Source collector actual browser DOM independently read; reviewer did not independently operate browser.')
    if code=='645618':
        source=PROJECT/'audit/integrity-20261009/portraits_a/villa-dom-evidence-20261009.json'
        item['retainedBrowserEvidence']=dict(path=str(source),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),evidenceKind='Source collector actually read browser DOM; independently reviewed retained JSON and matched UUID, reviewer did not independently operate browser.')
    item['independentFreshSourceFetch']=fetches.get(key)
    item['cropPreviewReviewed']='--reviewed' in sys.argv
    item['finalCircularRenderReviewed']=False
    item['canvasPaddingSuggestion']='Add roughly 10% canvas margin before circular mask where source margin is small; never invent missing hair or neck.'
    if code=='627888':
        item['correctedSourceProfileUrl']='https://www.wolves.co.uk/news/academy/20240710-202425-wolves-academy-scholars-inducted/'
        item['exactSourcePhotoEvidence']='portrait-b-cross-source-pages/605319.html.gz contains Josh Gracey named subsection immediately followed by exact s3xbmmbn/josh-gracey-1.jpg.'
    output.append(item)
for first in range(0,len(cells),12):
    sheet=Image.new('RGB',(780,1160),'#ededed')
    for offset,cell in enumerate(cells[first:first+12]):sheet.paste(cell,((offset%3)*260,(offset//3)*290))
    sheet.save(OUT/('portraits-b-crop-preview-'+str(first//12+1)+'.jpg'),quality=95)
result=dict(observedUtc=datetime.now(timezone.utc).isoformat(),reviewer='data_audit',readOnlySources=True,currentManifestCount=manifest['count'],reviewedCount=len(output),manifestSha256=hashlib.sha256(current_raw).hexdigest(),verified=sum(r['status']=='verified' for r in output),hold=sum(r['status']=='hold' for r in output),limitations='Fractions are proposed review rectangles, not final integrated circular crop approval. Identity evidence supports named portrait display only; no FC business identity is established.',entries=output)
(OUT/'portraits-b-cross-review.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8');print(result['reviewedCount'],result['verified'],result['hold'])
