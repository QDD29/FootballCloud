import json
import hashlib
from pathlib import Path
from collections import defaultdict

root = Path(__file__).resolve().parents[1] / 'audit/integrity-20261009/portraits_b'
records = json.loads((root / 'results.json').read_text(encoding='utf-8'))
ready = json.loads((root / 'ready-manifest.json').read_text(encoding='utf-8'))
by_hash = defaultdict(list)
mismatches = []
for p in records:
    path = Path(p['local_original_path'])
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    if digest != p['sha256']:
        mismatches.append(p['system_id'])
    by_hash[digest].append(p['system_id'])
target = root / 'manifest-integrity-review.json'
history = root / 'manifest-integrity-before-malcom-review.json'
if not history.exists():
    history.write_bytes(target.read_bytes())
report = {'date': '2026-10-09', 'method': 'B independently recomputed SHA256 of every current results.json local_original_path and compared against source manifest. File integrity is separate from actual manual image and source review.', 'records': len(records), 'unique_system_ids': len(set(p['system_id'] for p in records)), 'current_original_files': len(records), 'current_hash_mismatches': mismatches, 'duplicate_current_original_sha256': [v for v in by_hash.values() if len(v)>1], 'ready_count_at_review': ready['count'], 'held_current_original': [p['system_id'] for p in records if p['status'] != 'visually_verified_candidate'], 'malcom_resolution': 'Adopted1200square complete-head official Academy training photo after parent actual post DOM and B independent local named exactasset binding; old55x80px face preserved superseded, no AI used.', 'namespace_note': 'B did not modify shared media, business identity, database or deployment. REAL/GAME namespaces unchanged.'}
assert not mismatches
assert report['records'] == report['unique_system_ids'] == ready['count'] == 68
assert not report['held_current_original']
target.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
review_path = root / 'cross-a/contact-increment3-review-pending.json'
if review_path.exists():
    review = json.loads(review_path.read_text(encoding='utf-8'))
    review['method'] = 'B actually opened contact-increment-3.jpg via tools.view_image and individually viewed both full Joe Knight and Callan McKenna originals on2026-10-09. Full head and neck present; original file source names and saved observation bindings independently read.'
    (root / 'cross-a/contact-increment3-review.json').write_text(json.dumps(review, ensure_ascii=False, indent=2), encoding='utf-8')
print(report)
