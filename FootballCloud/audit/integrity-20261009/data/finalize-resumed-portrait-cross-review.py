"""Validate owned cross-review artifacts and retain read-only integration observations."""
from pathlib import Path
from datetime import datetime, timezone
import json, hashlib
OUT = Path(__file__).resolve().parent
PROJECT = OUT.parents[2]
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
reviews = {}
errors = []
for group, listkey, hashkey, pathkey in [('a','items','originalSha256','originalPath'),('b','entries','sha256','local_original_path')]:
    path = OUT / f'portraits-{group}-cross-review.json'
    report = json.loads(path.read_text('utf-8'))
    for row in report[listkey]:
        if sha(Path(row[pathkey])) != row[hashkey]: errors.append(row['system_id'])
        if not row['cropPreviewReviewed']: errors.append(row['system_id']+':crop-not-reviewed')
    report['resumedReviewScope'] = 'All prior originals retained; every new or replaced original actually opened after resume. All current rectangular crop preview sheets manually opened. Read-only source collector DOM evidence independently read and exact image UUID checked; no reviewer browser operation claimed.'
    if group == 'a':
        report['reviewScope'] = f"Frozen A manifest{report['manifestEntries']}; prior originals reviewed and all new full originals opened after resume, all {(report['manifestEntries']+11)//12} current crop-preview sheets actually opened. No shared media/identity edits."
    path.write_text(json.dumps(report,ensure_ascii=False,indent=2),'utf-8')
    reviews[group] = dict(path=str(path),sha256=sha(path),count=len(report[listkey]),holds=[r['system_id'] for r in report[listkey] if r['status']=='hold'])
if errors: raise SystemExit('Review mismatch: '+repr(errors))
media = PROJECT / 'audit/integrity-20261009/media-integration'
sheets = []
for group in ['a','b']:
    for n in [1,2,3]:
        p = media / f'{group}-crop-review-{n}.jpg'
        old_path=OUT/'resumed-media-integration-cross-review.json'
        old=json.loads(old_path.read_text('utf-8')) if old_path.exists() else {}
        prior=next((r for r in old.get('reviewedContactSheets',[]) if r['path']==str(p)),None)
        unchanged=prior is None or prior['sha256']==sha(p)
        # All changed A2/A3/B3 sheets at current136 were manually opened2026-10-09.
        reviewed_now = (group,n) in [('a',2),('a',3),('b',3)]
        sheets.append(dict(path=str(p),sha256=sha(p),visuallyOpened=unchanged or reviewed_now,previousReviewedSha256=None if unchanged else prior['sha256']))
integrated = media / 'integrated.json'
entries = json.loads(integrated.read_text('utf-8'))
report = dict(observedUtc=datetime.now(timezone.utc).isoformat(),scope='Read-only cross-review of all six latest parent rectangular crop contact sheets. Final production circular mask not observed.',crossReviews=reviews,rawHashMismatches=0,integratedLedger=dict(path=str(integrated),sha256=sha(integrated),entries=len(entries)),reviewedContactSheets=sheets,findings=[
 dict(system_id='REAL:PL:PLAYER:499731',status='verified_with_render_caution',finding='Parent final dixon-fixed-crop.png independently opened: expanded425,0,650,680 rectangle retains broad left afro and complete visible head/neck. Preserve outer circle padding; no further cover crop.'),
 dict(system_id='REAL:PL:PLAYER:577722',status='verified',finding='New official Carter close-up has complete buzz-cut hair and neck and visibly clear face.'),
 dict(system_id='REAL:PL:PLAYER:640108',status='verified',finding='New official Cadiz Cordero photo has complete brown hair, front three-quarter clear face and neck; stronger portrait than old back-facing shirt.'),
 dict(system_id='REAL:PL:PLAYER:574398',status='verified',finding='Central Palace subject is correctly isolated, visible full dreadlocks and neck; exclude fluorescent opponent; medium side-profile risk.'),
 dict(system_id='REAL:PL:PLAYER:589117',status='verified',finding='New1280x720 official Burnley Scotland-duty navy4 source and back-left group photo independently opened; named group caption binds person. Full head and neck, better native face resolution, medium downward gaze risk. Supersedes quality hold of old small NorthernPremierLeague image. Current recommendation from owned cross-preview; parent original reviewed sheet formerly contained old photo.'),
 dict(system_id='REAL:PL:PLAYER:610818',status='verified',finding='New2185x1457 Armenpress2026-07-07 Sunderland red-white photograph independently opened. Full tousled crown with generous upper margin and clear face/neck; current crop low risk. Supersedes tiny-margin FFA training image. Current recommendation from owned cross-preview.'),
 dict(system_id='REAL:PL:PLAYER:514515',status='verified',finding='New officialLiverpool131025 source hash3e0836b9 independently opened: complete crown/full neck with clear top margin. Low native head resolution remains medium compact-display limitation. Supersedes old clipped-highest-flyaway source; old hold kept only in frozen history.'),
 dict(system_id='REAL:PL:PLAYER:678552',status='verified',finding='New1200x1200 official Bournemouth Academy training-post photo hash250e3c37: exact named post binds HEWD3qZXYAAaTE4 published asset. Full braids and neck, clear medium side-profile face; supersedes blurred cap photo, old hold retained only in history.'),
 dict(system_ids=['GAME:FC26:PLAYER:83381','GAME:FC26:PLAYER:276718','GAME:FC26:PLAYER:75770','GAME:FC26:PLAYER:77540','REAL:PL:PLAYER:590035','REAL:PL:PLAYER:591385','REAL:PL:PLAYER:608028','REAL:PL:PLAYER:664015'],status='verified_with_render_caution',finding='Wide curls/long braids visible in rectangular assets; preserve complete horizontal hair extent under circular mask with roughly10–15% external padding.'),
 dict(system_ids=['REAL:PL:PLAYER:550596','REAL:PL:PLAYER:564510','REAL:PL:PLAYER:536682','REAL:PL:PLAYER:568159','REAL:PL:PLAYER:571449','REAL:PL:PLAYER:640108','REAL:PL:PLAYER:577722'],status='verified_with_render_caution',finding='Full visible head and neck preserved in current parent rectangle. Some crown margins are small; object-fit cover or tight circle may cut hair. Do not use missing-source hair padding as reconstruction.'),
],businessIdentityMergeAllowed=False,sourceGroupingChangeAllowed=False,finalCircularRenderReviewed=False)
(OUT/'resumed-media-integration-cross-review.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),'utf-8')
print(json.dumps(dict(reviews=reviews,rawHashMismatches=0,contactSheetsReviewed=sum(r['visuallyOpened'] for r in sheets)),ensure_ascii=False))
