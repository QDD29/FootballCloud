"""B independent review of A frozen 57, preserving source files and SHA evidence."""
import json,hashlib,re,gzip,html
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'audit/integrity-20261009/portraits_b';CROSS=OUT/'cross-a';A=OUT.parent/'portraits_a'
manifest=json.loads((CROSS/'frozen-manifest.json').read_text(encoding='utf8'));cache={x['system_id']:x for x in json.loads((CROSS/'cache-bindings.json').read_text(encoding='utf8'))};pub={x['system_id']:x for x in json.loads((CROSS/'public-bindings.json').read_text(encoding='utf8'))};gz={x['system_id']:x for x in json.loads((CROSS/'gzip-bindings.json').read_text(encoding='utf8'))}
# These primary pages and observed lead-image targets were actually read with web tools by B.
web={
'516234':{'page':'https://www.mancity.com/news/mens/who-is-manchester-citys-charlie-gray-63901602','observed':'Headline Who is City CharlieGray, 19yomidfielder academyUnder9; image19 actualclicktarget /meta/media/y2rirjfx/gray.jpg?width=1620.'},
'519909':{'page':'https://www.mancity.com/news/eds-academy/kian-noble-pl2-pots-nominee-63913743','observed':'HeadlineNoble PL2PlayerofSeason nomination; CityU21Englandyouthdefender; image15 clicktarget /meta/media/xgpjo4j0/noble.jpg?width=1620.'},
'554054':{'page':'https://www.mancity.com/news/mens/kaden-braithwaite-dad-black-history-month-63863294','observed':'KadenBraithwaite16yoCity debutWatford dedicatestodad; mainimage19 actualclicktarget /meta/media/n3hbgnhc/braithwaite-bhm-wide.jpg?width=1620.'},
'566213':{'page':'https://www.mancity.com/news/mens/who-is-stephen-mfuni-1-63903658','observed':'StephenMfuni17yoCitydebutExeter, Under9academy; mainimage19actualclicktarget /meta/media/4rllwrt4/stephen-mfuni-youth-league.jpg?width=1620.'},
'547720':{'page':'https://rochdaleafc.co.uk/tasker-joins-on-loan/','observed':'1September2026 namedCharlieTasker20yoBrightonfullbackloan, mainimage51actualtarget /wp-content/uploads/2026/09/Tasker-16x9-1.jpg.'},
'530331':{'page':'https://www.liverpoolfc.com/news/tommy-pilling-signs-first-professional-contract-lfc','observed':'1August2022 official17yoTommyPillingfromStHelensacademy5yo; mainimage2actualclicktarget exactbackend/acquiadam/2022-08/tommy-pilling-contract-01082022.webp?itok=o-S_Tp2g&width=1680.'},
'500058':{'page':'https://www.liverpoolfc.com/news/jayden-danns-signs-new-lfc-deal-and-joins-sunderland-loan','observed':'4February2025 JaydenDanns19yoLiverpoolnewdeal/Sunderlandloan; currentsourceHTML matches precisebasename/hash Jayden-Danns-030225_99619fa3a9b38a4fa8ba04a5d10d62eb inmigratedcontentful JPG, oldbackendWEBP sameassetstem.'},
'553747':{'page':'https://fcf.com.co/wp-content/uploads/2025/10/GUIA-DE-MEDIOS-MIUNDIAL-S20-8-de-octubre-.pdf#page=59','observed':'OfficialFCF2025U20guide actualwebPDFread + fullpage59PNG view_image: middlegreenkeeper AlexeiRojas, ArsenalFCENG, DOB28/09/2005,BasildonEngland184cm; otherkeepersLuisMena/JordanGarciaexcluded.'},
'82350':{'page':'https://www.avfc.co.uk/news/2024/april/05/hemmings-signs-pro-contract/','observed':'B independentlyread officialsearchfulltext5Apr2024GeorgeHemmingsfirstpro, JanuaryForest→VillaU18. A actualbrowserDOM snapshotread/hash: heading+body+imgalt andexactUUIDc9f89cb0-f32f-11ee-8a4b-15e8b160c6e7.'}
}
notes={'250735':'Actualfulloriginalview_image: CENTRAL youngerblackovercoat/blackturtleneck man Darko, leftolderbluejacket andrightgray/glasses are officials. Completehair/neck.', '499167':'Actualfulloriginalview_image: RIGHT Arsenal redwhite facingcamera; excludeLEFTVilla number6 back. Completebraids, clearface ~250px.', '516875':'Actualfulloriginalview_image: CENTERblackVillaGK, excludehugeblurredwhiteplayerLEFT. Wholehair/neck butface~70-100px, parentfinalnativecropqualityreview.', '554054':'Actualfulloriginalview_image: foregroundCENTERCityskyblue, fullbraids/neck, face~100-130px; avoid spectators. Parentfinalnativecropqualityreview.', '566213':'Actualfulloriginalview_image: soleforegroundCityskyblue, fullbraids/neck, sideface~100px. Parentfinalnativecropqualityreview.', '514515':'Actualfulloriginalview_image2000x1015 shows topmosthair strands cross topedge; qualityHOLD; A notified and removedoldready, awaitingreplacement.', '514315':'Actualfulloriginalview_image: soleLino blueRoversshirt scarfabovehead; completecurlyhair andneck, largeclearface.', '505079':'Actualfulloriginalview_image: genuine600squarefrontheadshotAlfie, wholehair nearupperedgebutoutlinevisible, neckcomplete.', '536682':'Actualfulloriginalview_image: soleAaronBott tealForestGK, generousmargin completehair/face/neck.', '568159':'Actualfulloriginalview_image: soleArchieWhitehallForestredstudio, leanedheadcompletehair/face/neck.', '571449':'Actualfulloriginalview_image: soleKeehanWillows tealForestGKstudio, generousmargin wholehair/face/neck.'}
specialfiles={'82350':A/'hemmings-dom-evidence-20261009.json','553747':A/'fcf-rojas-page-59.png'}
entries=[]
for i,p in enumerate(manifest):
    sid=p['system_id'];pid=sid.rsplit(':',1)[-1];original=A/'originals'/p['local_original_path'].replace('\\','/').rsplit('/',1)[-1];sha=hashlib.sha256(original.read_bytes()).hexdigest()
    bindings=[x for x in cache[sid]['cached_bindings'] if not Path(x['path']).name.startswith('pl-')]+gz[sid]['bindings']
    if pub.get(sid,{}).get('asset_hits'):bindings.append(pub[sid])
    extra=[]
    if pid in specialfiles:
        f=specialfiles[pid];extra.append({'path':str(f),'sha256':hashlib.sha256(f.read_bytes()).hexdigest()})
    observed=web.get(pid)
    source_status='verified_source_photo_binding' if bindings or observed else 'source_binding_unresolved'
    # Brad vs Bradley and shorter Bastien form are explicit official aliases, not cross-source numeric guesses.
    alias='OfficialDOMBradBurrowes aliasBradley' if pid=='80816' else 'OfficialarticleMeupiyou andBastien shortform match fullrequestedname' if pid=='560248' else None
    quality='hold_clipped_hair' if pid=='514515' else 'native_crop_review_small_face' if pid in {'516875','554054','566213'} else 'pass_original'
    entries.append({'system_id':sid,'name':p['name'],'original_path':str(original),'sha256':sha,'manifest_sha_matches':sha==p['sha256'],'source_status':source_status,'source_bindings':bindings,'actual_web_observation':observed,'extra_artifacts':extra,'alias_note':alias,'visual_review':{'method':'B manually viewed cross-a/contact1..5 covering57originals; separatelyopened flagged originals; originalsandcontactsreviewed, not download-only','contact_page':i//12+1,'notes':notes.get(pid,'Truehuman visible in namedsource candidate, wholeheadoutline/neck atcontactscale; no obviouslogo/silhouette/otherpersonsubstitution.'),'quality':quality},'attribution':p.get('attribution'),'final_status':'hold_quality' if quality.startswith('hold') else 'verified_original_candidate' if source_status.startswith('verified') else 'hold_source'})
current=json.loads((A/'ready-manifest.json').read_text(encoding='utf8'));current=current.get('entries',[]) if isinstance(current,dict) else current;before={x['system_id']:x['sha256'] for x in manifest};new=[x for x in current if before.get(x['system_id'])!=x['sha256']]
increment=[]
for p in new:
    pid=p['system_id'].rsplit(':',1)[-1]
    if pid not in {'504296','547801'}:continue
    dom=OUT.parent/'root-sources'/('ebere-dom.json' if pid=='504296' else 'bates-dom.json');d=json.loads(dom.read_text(encoding='utf8'));original=A/'originals'/p['local_original_path'].replace('\\','/').rsplit('/',1)[-1];sha=hashlib.sha256(original.read_bytes()).hexdigest()
    assert p['name'] in d['text'] and p['image_url'] in str(d['images'])
    item={'system_id':p['system_id'],'name':p['name'],'original_path':str(original),'sha256':sha,'manifest_sha_matches':sha==p['sha256'],'source_status':'verified_source_photo_binding','source_bindings':[{'path':str(dom),'sha256':hashlib.sha256(dom.read_bytes()).hexdigest(),'method':'B independentlyreadactualsavedparentbrowserDOM textandimages','name':p['name'],'exact_image':p['image_url']}],'visual_review':{'method':'B actualindividualfulloriginalview_image 2026-10-09','notes':'Single seatedEvertonbluekit playercenter, generousuppermargin, completehairandneck, clearlargeface; Cobybraids/Batesbrownfringe distinctsubjects.','quality':'pass_original'},'attribution':p['attribution'],'final_status':'verified_original_candidate'}
    increment.append(item);entries.append(item)
(CROSS/'increment-manifest.json').write_text(json.dumps(increment,ensure_ascii=False,indent=2),encoding='utf8')
if increment:
    from PIL import Image,ImageDraw,ImageOps
    contact=Image.new('RGB',(1000,650),'white');draw=ImageDraw.Draw(contact)
    for i,x in enumerate(increment):
        img=ImageOps.exif_transpose(Image.open(x['original_path'])).convert('RGB');img.thumbnail((480,550));contact.paste(img,(i*500+(500-img.width)//2,30));draw.text((i*500+10,590),x['system_id']+' '+x['name'],fill='black')
    contact.save(CROSS/'contact-increment-1.jpg',quality=93)
duplicates={}
for e in entries:duplicates.setdefault(e['sha256'],[]).append(e['system_id'])
dups=[x for x in duplicates.values() if len(x)>1]
reviewed={x['system_id']:x['sha256'] for x in entries};unreviewed=[x for x in current if reviewed.get(x['system_id'])!=x['sha256']]
report={'reviewer':'portraits_b','date':'2026-10-09','scope':'A frozen57 originals plus separatelyreviewedEvertonincrement2, separatelynamespacedREAL/GAME, withcurrentmanifestcomparison','count':len(entries),'hash_pass':sum(x['manifest_sha_matches'] for x in entries),'source_pass':sum(x['source_status'].startswith('verified')for x in entries),'quality_holds':[x['system_id']for x in entries if x['final_status']=='hold_quality'],'small_face_review':[x['system_id']for x in entries if x['visual_review']['quality']=='native_crop_review_small_face'],'declared_sameperson_display_reuse':dups,'namespace_note':'RowswellandOriola repeatedREAL/GAME sha correspondsamepublicperson; separatebusinessIDs remain. No IDunification, no pretendingnumericcrosssource identity.','current_A_ready_count':len(current),'current_unreviewed_new_or_changed':[{k:x.get(k)for k in ['system_id','name','sha256','local_original_path','profile_url']}for x in unreviewed],'entries':entries}
(CROSS/'report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
lines=['# B 对 A 候选独立互审','',f'冻结57+增量2，共审查 {len(entries)} 条，SHA {report["hash_pass"]}/{len(entries)}；来源绑定 {report["source_pass"]}/{len(entries)}。5 页冻结联系表逐页实际查看，并单独打开11张关键原图及Coby Ebere/Callum Bates2张增量原图。','', 'Michael Laffey 514515 原图发顶裁断，已通知 A 撤旧 ready 更换。Ronnie Hollingshead、Kaden Braithwaite、Stephen Mfuni 原图真实完整，但脸较小，应以最终原生裁切质量验收。','',f'当前 A ready {len(current)} 条；未审新增或换图 {len(unreviewed)} 条。','', 'Rowswell、Oriola 同一真人在 REAL/GAME 各有一条，重复照片是已声明展示复用，未合并业务身份。','', '| ID | 姓名 | 来源 | 质量 |','|---|---|---|---|']
lines += [f'| {x["system_id"]} | {x["name"]} | {x["source_status"]} | {x["visual_review"]["quality"]} |'for x in entries]
(CROSS/'report.md').write_text('\n'.join(lines)+'\n',encoding='utf8');print({k:v for k,v in report.items()if k!='entries'})
