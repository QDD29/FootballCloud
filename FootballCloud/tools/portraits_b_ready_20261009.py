"""B audit delivery manifest; explicitly reviewed original photos only."""
import json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/portraits_b'
rows=json.loads((OUT/'results.json').read_text(encoding='utf-8'))
excluded=set()
notes={
'574398':'FrancoUmeh is foregroundCENTER Palace redblueplayer dribbling, exclude Southamptonyellowplayers left/right anddistantPalaceteammateleft. Newofficialdeparturephoto4860x3220 individually manually viewed: wholeclearbraidedhair with broadtopmargin and detailedsideface. Supersedes tiny oldactionphoto.',
'610818':'FinnGeragusian foregroundCENTER Sunderlandredwhite jersey running/smiling inArmenpress2026-07-07 namedfirstproarticle. Original2185x1457 individually manually view_image reviewed andparentindependentlyapproved; wholelightbrown hair with150+px topmargin, clear~200px face andneck; excludenavyyellow opponentbehind. Fullarticle/image16 exactassetkey corroborates name+club; oldernear-top FFAtrainingretainedsuperseded; ambiguousscarfportraitheld, notadopted.',
'678552':'Malcom Dacosta Gonzalez is the only clear foreground player in red/navy Ecuador training shirt, half-side face looking left. Official Academy post 26March2026 names him and publishes exact HEWD3qZXYAAaTE4 asset, verified in saved actual DOM. Original1200x1200 manually viewed: whole cornrow braided hair with broad top margin, clear native face about180x210px and full neck. Crop near x480-685, y85-365 with sufficient top margin; exclude distant background people. Old55x80px Bournemouth action reference retained superseded; no AI used.',
'630668':'Single MalikOlayiwola EvertonBLUE kit standingrightofcrest, fullbraidedhair and neck, frontface. Officialnamedfirstpro DOM exactsource; original3200x2133 individually manually viewed, generousuppermargin. Crop personright,excludecrestleft.',
'590040':'Single JimmySinclair officialForest redstudio portrait1350square, full darkhair and neck, individually manually viewed. Crop centerface with uppermargin.',
'687076':'Single LaminSillah officialForest redshirt frontstudio portrait2400square, wholehair andclearface/neck, individually manually viewed. Sameofficialnamedasset as160thumbnail atsource.',
'623095':'YangMinHyuk is foregroundwhiteGangwonkit, darkcenterpartedhair, lookingleft with completehair and neck, original1600x2000 individually manually viewed. Exclude distantblackredopposition. Explicit CC BY-SA4.0 filenamecaption verified metadata retained.',
'658013':'CharlieStevens is foreground RIGHT/CENTER Poole redwhite shirt, darkwavyhair lookingdown. Exclude oppositionblondblueplayerleft. Official namedprofile photo1853x2328 individually manually viewed: wholehead, neck and face with generousuppermargin. Independent namedPooleprogramme confirmsidentity.',
'601956':'SaheedOlagunju is foreground ChelseaBLUE playercenter/right infrontofgoal; exclude distantblurredoppositionleft. Completehead and shorthair with uppermargin; original3618x2412 individually manually viewed, clear sideface detail.',
'589117':'MurrayCampbell foregroundScotlandNAVYnumber4, fullbrownhair/neck and~140px clearface slightlydown/side; excludeTurkeyWHITE19leftbehind. OfficialBurnley26February2024namedinterview hero1280x720 individually manually viewed andparentindependentlyapproved. SamearticlecaptionexplicitBACKLEFTMurrayinScotlandteamphoto p589117-bb96643926.jpg navy4frontface manuallyviewed corroboratesidentitywithinonesource/event. SupersedesblurryNPL50pxface.',
'577731':'Named official BenBroggio front transparentVilla claret headshot; wholehair, neck and shoulders present. Original2400square individually manually viewed, identicalofficialasset at clear resolution supersedes160square.',
'643000':'Single official RhysOakley front transparentVilla yellowGK portrait1350square; wholehair and neck clear, individually manually viewed.',
'644593':'Single foreground KianMcMahonBrown Burnley claret long-sleeve training, dark curlyhair complete with uppermargin. Official latestloan article namedMcMahonBrownstanding750x500 actualpublishedproxy individually manually viewed; crop foregroundcenterface, exclude blurryothersright.',
'659290':'Single MohamedKone Annecy redshirt againstwhitewall, frontface and fullbraidedhair clear with large topmargin. Original2048x1152 individually manually viewed; officialAnnecyarrival fromVilla and ASEC born2007-07-03 evidence excludes older same-nameGK.',
'611926':'Single AmaraNallo in blue HJK training5, facingleft, fullbraidedhair with visible uppermargin. Official HJK departure announcement bindsLiverpoolloan identity. Original1920x1080 individually manually viewed; supersedes clipped Liverpoolhero.',
'664015':'Single LeonRouth standard front transparentVilla claret portrait, whole curlyhair and clear neck. Full1350square original individually manually viewed.',
'645618':'Brad/BradleyBurrowes single front transparentVilla claret portrait, wholehair and neck; official Villa Under21 LoanedOut Wigan roster namedimg. Full2400x2397 individually manually viewed; replaces blurredCommons fieldphoto, oldphoto metadata retained.',
'704962':'Named EllisClark foreground Burnley claret player on LEFT of official reactionposter, complete blondhair, face profile. Original889x500 individually manually viewed; crop head-neckleft andexclude clublogos/righttext.',
'606796':'Single Newcastle goalkeeper59 gray training kit, full clear head with top margin; original3828x2871 individually manually viewed. Crop head and neck center.',
'629068':'Single Northern Ireland yellow9, celebrating with finger near temple; uncropped999x562 original individually manually viewed, full blond hair and top margin. Supersedes old500x250 cropped banner.',
'680832':'Tye is Spurs WHITE/NAVY player on RIGHT, facing left; red opposition number10 on left excluded. Official adjacentTyeHall caption exact18.jpg; complete hair and face, original individually manually viewed.',
'645551':'Official Ceadach ONeill transparent1080x1920 front portrait, red Arsenal kit, full hair and neck. Actual namedportrait_1080_1920 asset individually manually viewed.',
'704232':'Single George Brierley claret Burnley training76, blond hair complete with upper margin; original1920x1080 individually manually viewed. Crop head and neck center.',
'647960':'Foreground young curly blond Oliver Pimlott navy Burnley kit, full hair and upper margin; cropped right-hand otherperson torso excluded. Original1905x1270 individually manually viewed.',
'589507':'OnlynamedLeonChiwome seatedinstadiumstairs darkhoodie, completecurlyhair,2400x1350 originalmanuallyviewed; cropcenterfaceandneck abovehands.',
'580919':'ForegroundCityskyblueplayerwithbraidscenter, otherplayersdistantbackgroundexcluded; completeheadandneck,976x651 originalmanuallyviewed; explicitnamedTyroneinterviewimage21,notFloydbrother.',
'608028':'OfficialKhariRanson actualportrait_1080_1920 image9eca33e1e98f; full1080x1920 completehairtransparentheadshotinGKyellow manuallyviewed, supersedesog1800x1200whichcutforehead.',
'616957':'OnlynamedWestHam Ajala studio cutout; complete braidedhair, use alpha-composite solid background to avoid raw alpha display artifacts; original1274square manuallyviewed.',
'627888':'Onlyperson seated signingWolvescontract in darkblue suit, wholehair with uppermargin, jerseyGRACEY ontable; full2400x1350 manuallyviewed.',
'640108':'SingleAntoñito/AntonioCordero standingin Cadizpalesleeveless trainingtop onpitch, frontthreequarterface smiling. Officialindividualinterviewphoto1200x800 individually manually viewed: wholebrownvoluminoushair, generousuppermargin, clearface andneck. ReplacesNUFCbackjerseyphoto; excludearmtattoo fromhead-neckcrop.',
'618027':'SinglefrontTJ/TheodoreCarroll transparentVilla claretstandardportrait1350square individually manually viewed. Wholecurlyblackhair, clearface and complete neck. OfficialVillaU21namedimg/profile source; supersedes blurredCommonsfieldphoto. CopyrightVilla, noCommonslicenseapplies to replacement.',
'591385':'Official Fulham exact named bio image; single person front studio portrait with full braided hair and white top margin. Full1200square original manually viewed.',
'718875':'Official Liverpool academy hero namedMorTallaNdiaye; single redkit studio portrait, completehead, modest topmargin. Original2000x1015 manually viewed; SenegalAmitieJan2026transfer bridges fullnameTallaNdiaye.',
'576323':'Foreground light-blue Burnley training top, curly-haired subject center; exclude blurred teammate on left.',
'576980':'Only seated subject, turquoise Palace training top, signing contract; crop face above paper.',
'577722':'SingleCarterPinnington closeface LiverpoolRED/BLACK warmupshirt, facingright, wholebuzzcuthair andneck with generousuppermargin. Latestofficialnameddeparturephoto1920x1080 individually manually viewed, clearface~500pixels. Replacesdistantoldmatchphoto.',
'579075':'Foreground player Palace YELLOW kit number25 on right, kicking ball; exclude Forest red opposition. Full hair intact. Original2400x1600, face around x=1550,y=580; crop head-neck including braided hair.',
'587433':'Only person center; crop face above hand, shirt mannequin absent.',
'589100':'Only person center-right holding Brighton shirt; crop head above shirt.',
'604988':'Foreground navy Brighton shirt left of center, long brown hair; exclude teammate on right.',
'605319':'Only person in black Wolves training top, center.',
'627550':'Only person in turquoise goalkeeper top, center; crop head above folded arms.',
'643473':'Only blond person in foreground, head profile center-right. Full original3594x2021 retained without crop query; whole hair visible.',
'617719':'Only young person seated signing contract, green Liverpool jacket center; full uncropped1920x1080 original; crop head above paper.',
'580921':'Only skyblue City player jogging, center-right; face side profile, full hair, no other subject.',
'589121':'Only young player holdingAlloa shirt, blacktop; full headcenter. Article StMirrenloan2024confirmedWolveshistoryDOB2006-04-25.',
'590760':'Only player whiteTshirt seated signingRijekacontract; headcenter, wholeheadnotclipped.',
'595480':'Floyd is young player in CENTER holding scholarshipcap; left and right suited adults are not him. Official FLOYD SAMBA gallery caption explicitly links this photo. Crop center younghead.',
'613232':'Scotland national studio portrait, lone person center; uncropped5506x3695, fullheadandtopmargin. DOB2007-03-06 officialScottishFA,notolderJamesWilson.',
'666607':'Black Newcastle training top person to right of shirt mannequin; crop person, exclude shirt mannequin.',
'591894':'Single smiling ZyanBlake redForestshirt greybackground official600squareportrait; whole black curly hair with about24px top margin, clearface and complete neck. Exact profile DOM named alt/imageUUID independentlyread locally and original individuallyviewed.',
'685628':'Only person wearing beige shirt seated in yellow stadium, right of center.',
}
ready=[]
for p in rows:
    if not p.get('local_original_path'):continue
    if p['source_id'] in excluded:
        p['status']='candidate_held_for_review'
        if p['source_id']=='678552':
            p['visual_review']['quality_status']='held_low_native_face_resolution'
            p['visual_review']['hold_reason']='Parent and C do not approve old55x80px face; better1200square Ecuador training original preserved pending official post binding. Excluded from ready delivery until hold resolved.'
        if p['source_id']=='618027':p['visual_review']={'date':'2026-10-09','method':'Full original manually viewed','finding':'True named player photograph; face substantially blurred and small. Held for a sharper replacement, excluded from ready-manifest.'}
        continue
    if p['source_id'] not in notes and not p.get('visual_review'):continue
    p['visual_review']={'date':'2026-10-09','method':'B agent manually viewed contact sheets and individually opened new full originals with view_image; individual findings recorded below','finding':'True human photograph; named source and source-roster team cross-checked. '+notes.get(p['source_id'],'Single named player; center head and neck. Preserve enough top margin; inspect crop at final output resolution.')}
    p['status']='visually_verified_candidate'
    if p['source_id']=='618027':
        p['license']=None
        p['attribution']='Aston Villa official team directory portrait; copyright remains with publisher, no open license asserted.'
    for evidence in p['identity_evidence']:
        if p['source_id']=='579075' and isinstance(evidence.get('details'),str):evidence['details']=evidence['details'].replace('Arsenal red opposition','Forest red opposition')
    p['identity_evidence'].append({'source':'Original imported PL/FPL source row','stable_source_id':p['source_id'],'name':p['name'],'teams':p['source_team_names'],'row':p['source_links']}) if not any(e.get('source')=='Original imported PL/FPL source row' for e in p['identity_evidence']) else None
    if p['source_id']=='587178':
        p['nationality']='Turkey'
        p['attribution']='Sidney.Cortez, Yasin Özcan RSC Anderlecht 2025, photographed 2025-08-21; CC BY-SA 4.0 https://creativecommons.org/licenses/by-sa/4.0/ ; indicate portrait cropping, retain same license.'
        p['license']={'name':'CC BY-SA 4.0','url':'https://creativecommons.org/licenses/by-sa/4.0/','file_page':'https://commons.wikimedia.org/wiki/File:Yasin_%C3%96zcan_RSC_Anderlecht_2025.jpg','author':'Sidney.Cortez'}
        p['identity_evidence'].append({'source':'Wikimedia Commons named file caption','name':'Yasin Özcan','details':'Turkish football player with RSC Anderlecht in 2025, matching official Besiktas profile 5314 DOB 2006-04-20 and Aston Villa loan history. Commons original manually viewed.'})
    if p['source_id']=='576756':
        p['nationality']='Netherlands'
        p['license']={'name':'CC BY-SA 4.0','url':'https://creativecommons.org/licenses/by-sa/4.0/','author':'Bé Speelman','file_page':'https://commons.wikimedia.org/wiki/File:Zepiqueno_Redmond_(cropped).jpg'}
        p['attribution']='Bé Speelman / wikiportret.nl, 2024-11-16, Zépiqueno Redmond after Netherlands U19 v Kazakhstan, CC BY-SA 4.0; original EXIF rotated90CCW, honor EXIF before cropping; indicate additional cropping and preserve license. VRT ticket2024111610008272.'
        p['visual_review']['finding']='Single named Netherlands youth footballer; downloaded photo EXIF orientation must be honored with ImageOps.exif_transpose before cropping.'
        p['identity_evidence'][0]['source']='Wikimedia named portrait and Wikipedia club-history corroboration'
        p['identity_evidence'].append({'source':'Commons named file metadata verified public search','url':p['license']['file_page'],'details':'Depicts Zépiqueno Redmond, Netherlands U19 after Kazakhstan match2024-11-16. WikipediaDOB2006-06-22 and official Villa arrival/loan references connect to imported Villa roster.'})
    if p['source_id']=='590035':p['identity_evidence'][0]['source']='Wikimedia named photograph and Wikipedia club-history corroboration'
    entry={k:p.get(k) for k in ['system_id','source_id','name','name_variants','birth_date','nationality','sourceIDs','profile_url','image_url','date','local_original_path','format','size','sha256','identity_evidence','attribution','license','visual_review']}
    entry['crop_suggestion']=notes.get(p['source_id'],'Center single player face and neck, add top margin; original may have transparency or existing cropped top, use other verified source variant if needed.')
    ready.append(entry)
(OUT/'results.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
(OUT/'ready-manifest.json').write_text(json.dumps({'owner':'portraits_b','date':'2026-10-09','count':len(ready),'entries':ready},ensure_ascii=False,indent=2),encoding='utf-8')
print(len(ready))
