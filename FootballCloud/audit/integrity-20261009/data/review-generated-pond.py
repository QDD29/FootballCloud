"""Write independent manual review of already generated Pond media; edits data only."""
from pathlib import Path
from datetime import datetime, timezone
from PIL import Image
import json, hashlib
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]
ROOT=PROJECT/'audit/integrity-20261009'
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
evidence=ROOT/'imagegen/alfie-pond-generation-evidence.json'
ev=json.loads(evidence.read_text('utf-8'))
reference=ROOT/'portraits_a/originals/REAL_PL_PLAYER_517179.jpg'
generated=ROOT/'imagegen/alfie-pond-generated-final.png'
copy=ROOT/'media-integration/display-copies/real-p517179.png'
assert sha(reference)==ev['reference_sha256']
assert sha(generated)==ev['final_generated_sha256']
im=Image.open(generated)
report=dict(observedUtc=datetime.now(timezone.utc).isoformat(),system_id='REAL:PL:PLAYER:517179',name='Alfie Pond',status='approved_as_explicitly_labelled_ai_derivative',mediaKind='AI_DERIVED',countAsRealPhotography=False,
 referenceIdentity=dict(status='confirmed',path=str(reference),sha256=sha(reference),visuallyOpened=True,sourcePage=ev['reference_page'],sourceImageUrl=ev['reference_image_url'],independentWebObservation=dict(method='Reviewer web.open article and click its observed lead-image25',articleTitle='Crewe complete first 2026 signing as another defender departs',date='2026-01-05',publisher='Crewe Nub News',author='Ryan Parker',facts='Lead-photo caption explicitly identifies Alfie Pond, age21 centre-back, Wolves loan to Crewe, credit Crewe Alex. This is named public press photography. Article body corroborates Wolves/Exeter/Stockport history.',imageClickResult='Exact nub.news/api/image/719883/article.jpeg target returned with Cache miss; original image was separately opened locally, no successful web pixel fetch claimed.'),sourceLimitation='Reference source cuts highest hair at top; not approved as a complete photographic head portrait.'),
 generatedVisualReview=dict(path=str(generated),sha256=sha(generated),size=list(im.size),mode=im.mode,visuallyOpened=True,transparentBackground=True,alphaBoundingBox=list(im.getchannel('A').getbbox()),quality='Full visible reconstructed crown, both ears, complete neck and blue/yellow collar, clear face and upper canvas margin. No second subject or text. Adequate head-and-neck display candidate.',likeness='Side-by-side manual review finds broadly similar eye region, nose, smile, ears, facial proportions, light-brown swept hair and collar to verified reference. It is a visual similarity assessment, not biometric verification or a guarantee of unchanged facial pixels.',reconstruction='Top-of-hair contour and sharpened detail are AI-derived; source does not prove reconstructed strands or facial texture as photographed reality.',minorArtifact='Small thin color/alpha fringe at bottom shirt edge is visible in full1254px output; outside head/neck and low impact in intended portrait framing.'),
 generatedEvidence=dict(path=str(evidence),sha256=sha(evidence),tool=ev['tool'],authorization=ev['authorization']),
 integratedDisplayCopy=dict(path=str(copy),sha256=sha(copy),visuallyOpened=True,rectangularCropReview='Complete reconstructed head and neck remain visible; keep top/side external space before circular masking.',finalCircularRenderReviewed=False),
 labelling=dict(codePath=str(PROJECT/'football-portal/src/main/webapp/assets/media.js'),codeSha256=sha(PROJECT/'football-portal/src/main/webapp/assets/media.js'),observed='AI_DERIVED conditional adds AI-assisted reference-photo description to alt, title and data-fc-media-provenance; no photographic-authenticity claim.',creditsPageReview='Parent pending integration/deployment; not independently reviewed in live UI.'),
 businessIdentityMergeAllowed=False,sourceGroupingChangeAllowed=False,limitations=['Reference identity confirmed separately from generated likeness/quality.','AI-generated image does not establish player identity, current club, historical affiliation or source dataset links.','AI-generated record must remain separately counted and clearly labelled.'])
(OUT/'generated-review.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),'utf-8')
print(report['status'],sha(generated))
