"""Retain independent visual/provenance review of Brooks and combine AI records."""
from pathlib import Path
from datetime import datetime,timezone
from PIL import Image
import json,hashlib
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]; ROOT=PROJECT/'audit/integrity-20261009'
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
ep=ROOT/'imagegen/alfie-brooks-generation-evidence.json'; ev=json.loads(ep.read_text('utf-8'))
ref=Path(ev['reference_file']); gen=Path(ev['generated_file']); cp=ROOT/'media-integration/display-copies/real-p491460.png'
assert sha(ref)==ev['reference_sha256']; assert sha(gen)==ev['generated_sha256']
rows=json.loads((ROOT/'portraits_a/results.json').read_text('utf-8')); row=next(r for r in rows if r['system_id']=='REAL:PL:PLAYER:491460')
pl=ROOT/'portraits_a/pages/pl-491460.html'; txt=pl.read_text('utf-8'); assert 'Alfie Brooks' in txt and '491460' in txt
im=Image.open(gen)
report=dict(observedUtc=datetime.now(timezone.utc).isoformat(),system_id=row['system_id'],name=row['name'],status='approved_as_explicitly_labelled_ai_derivative',mediaKind='AI_DERIVED',countAsRealPhotography=False,
 referenceIdentity=dict(status='confirmed',path=str(ref),sha256=sha(ref),visuallyOpened=True,subject='Only GREEN goalkeeper on RIGHT half; white-shirt personLEFT is defender Freddie Cook and excluded.',sourcePage=row['profile_url'],sourceImageUrl=row['image_url'],retainedEvidence=row['identity_evidence'],officialPlEvidence=dict(path=str(pl),sha256=sha(pl),finding='Exact PL491460 name Alfie Brooks; separate provider/source IDs not merged. Source collectors corroborate DOB2003-10-15/goalkeeper history Telford then Wolves using named profiles.'),identityLimitation='Reference head is relatively small action face; evidence establishes person, not detail of new synthetic texture.'),
 generatedVisualReview=dict(path=str(gen),sha256=sha(gen),size=list(im.size),mode=im.mode,visuallyOpened=True,alphaBoundingBox=list(im.getchannel('A').getbbox()),quality='Entire reconstructed curly brown crown, visible ears, complete neck and green collar; clear face, no second player/text. Actual upper margin approximately5 percent rather than prompt-requested12 percent; current rectangular framing retains full hair.',likeness='Side-by-side manual inspection broadly matches right green goalkeeper reference in curly hair, brow/eye region, nose/jaw, skin tone and serious slight three-quarter expression. Generated high-resolution face texture and expanded crown are inferred, not original captured photography or biometric verification.',minorArtifact='Thin green/yellow alpha fringe near some hair/shirt edges; small at avatar scale, outside core facial features.'),
 generatedEvidence=dict(path=str(ep),sha256=sha(ep),tool=ev['tool'],authorization=ev['authorization']),
 integratedDisplayCopy=dict(path=str(cp),sha256=sha(cp),visuallyOpened=True,rectangularCropReview='Full reconstructed head and neck remain visible; final circular mask must preserve hair width and top margin.',finalCircularRenderReviewed=False),
 labelling=dict(mediaKind='AI_DERIVED',codePath=str(PROJECT/'football-portal/src/main/webapp/assets/media.js'),codeSha256=sha(PROJECT/'football-portal/src/main/webapp/assets/media.js'),observed='Actual source conditional appends AI-assisted-reference description to image alt/title and data-fc-media-provenance; staged record explicitly AI_DERIVED.',creditsLivePageReview=False),businessIdentityMergeAllowed=False,sourceGroupingChangeAllowed=False)
(OUT/'generated-brooks-review.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),'utf-8')
pp=OUT/'generated-pond-review.json'
pond=json.loads(pp.read_text('utf-8')) if pp.exists() else json.loads((OUT/'generated-review.json').read_text('utf-8'))
pp.write_text(json.dumps(pond,ensure_ascii=False,indent=2),'utf-8')
combined=dict(observedUtc=datetime.now(timezone.utc).isoformat(),count=2,photographicRecords=0,aiDerivedRecords=2,entries=[pond,report],limitation='Independent reference identity confirmation and approximate generated likeness/quality reviews are separate. Final live circular rendering and credits page pending deployment review.')
(OUT/'generated-review.json').write_text(json.dumps(combined,ensure_ascii=False,indent=2),'utf-8')
print('Approved explicit AI derivatives:2; real-photography count:0')
