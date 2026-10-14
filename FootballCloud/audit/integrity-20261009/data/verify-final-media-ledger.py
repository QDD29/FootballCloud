"""Read-only integrated media/source cross-check; does not repeat HTTP testing."""
from pathlib import Path
from datetime import datetime, timezone
import hashlib
import json
from PIL import Image

OUT = Path(__file__).resolve().parent
PROJECT = OUT.parents[2]
MEDIA = PROJECT / 'audit/integrity-20261009/media-integration'

def digest(p):
    return hashlib.sha256(Path(p).read_bytes()).hexdigest()

evidence = {}
review_paths = []
for group, key, hkey in [('a', 'items', 'originalSha256'), ('b', 'entries', 'sha256')]:
    path = OUT / f'portraits-{group}-cross-review.json'
    report = json.loads(path.read_text('utf-8'))
    review_paths.append(dict(path=str(path), sha256=digest(path)))
    for row in report[key]:
        assert row['status'] == 'verified' and row['cropPreviewReviewed']
        evidence[row['system_id']] = dict(sha256=row[hkey], mediaKind='PHOTOGRAPHY', path=str(path))
path = OUT / 'generated-review.json'
generated = json.loads(path.read_text('utf-8'))
assert generated['photographicRecords'] == 0 and generated['aiDerivedRecords'] == 2
review_paths.append(dict(path=str(path), sha256=digest(path)))
for row in generated['entries']:
    assert row['mediaKind'] == 'AI_DERIVED' and not row['countAsRealPhotography']
    evidence[row['system_id']] = dict(sha256=row['generatedVisualReview']['sha256'], mediaKind='AI_DERIVED', path=str(path))

ledger_path = MEDIA / 'integrated.json'
ledger = json.loads(ledger_path.read_text('utf-8'))
errors = []
rows = []
for system_id, entry in ledger.items():
    approved = evidence.get(system_id)
    issues = []
    original_hash = digest(entry['local_original_path'])
    display_hash = digest(entry['display_copy'])
    size = list(Image.open(entry['display_copy']).size)
    crop = entry['crop']
    x, y, w, h = crop['rect']
    ai = crop.get('mediaKind') == 'AI_DERIVED'
    if original_hash != entry['sha256']: issues.append('original_hash')
    if display_hash != entry['display_sha256']: issues.append('display_hash')
    if size != crop['size']: issues.append('crop_size')
    if not (x >= 0 and y >= 0 and w > 0 and h > 0 and x+w <= size[0] and y+h <= size[1]): issues.append('crop_bounds')
    if approved is None or approved['sha256'] != original_hash: issues.append('cross_review_hash')
    elif ai != (approved['mediaKind'] == 'AI_DERIVED'): issues.append('media_kind')
    cross = entry.get('cross_review', {})
    if cross.get('source_sha256') != original_hash: issues.append('integrated_cross_review_hash')
    if not system_id.startswith(('REAL:PL:PLAYER:', 'GAME:FC26:PLAYER:')): issues.append('namespace')
    errors.extend(dict(system_id=system_id, kind=i) for i in issues)
    rows.append(dict(system_id=system_id, mediaKind='AI_DERIVED' if ai else 'PHOTOGRAPHY', originalSha256=original_hash, displaySha256=display_hash, crop=crop, approvedEvidence=approved, issues=issues))
if set(ledger) != set(evidence): errors.append(dict(kind='reviewed_integrated_id_set', missing=sorted(set(evidence)-set(ledger)), unexpected=sorted(set(ledger)-set(evidence))))
result = dict(observedUtc=datetime.now(timezone.utc).isoformat(), readOnly=True, ledgerPath=str(ledger_path), ledgerSha256=digest(ledger_path), entries=len(rows), photographicRecords=sum(r['mediaKind']=='PHOTOGRAPHY' for r in rows), aiDerivedRecords=sum(r['mediaKind']=='AI_DERIVED' for r in rows), reviewFiles=review_paths, errors=errors, items=rows, limitations=['Local source/display bytes, identity evidence and crop bounds are independently checked. HTTP and live portal rendering are verified by parent, not claimed by this script.', 'Repeated source photography may be separately attached to REAL/GAME display identities without merging business identities.'])
(OUT / 'final-media-ledger-cross-review.json').write_text(json.dumps(result, ensure_ascii=False, indent=2), 'utf-8')
print(json.dumps({k:result[k] for k in ['entries','photographicRecords','aiDerivedRecords','errors']}, ensure_ascii=False))
if errors: raise SystemExit(1)
