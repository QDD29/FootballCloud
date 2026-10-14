"""Merge separately audited portrait downloads without losing existing assets."""
import hashlib
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
WEB = ROOT / 'football-portal/src/main/webapp'
PREVIOUS = ROOT / 'audit/media/20261008-portraits'
ROUND = ROOT / 'audit/media/20261008-portraits-round2'


def main():
    base = json.loads((ROUND / 'baseline-download-audit.json').read_text(encoding='utf-8'))
    baseline = json.loads((ROUND / 'baseline.json').read_text(encoding='utf-8'))
    allowed = {str(row['id']) for row in baseline['unresolved']}
    results = {str(row['id']): row for row in base['results']}
    added = []
    for filename in ('network-results.json', 'clubs-results.json'):
        report = json.loads((ROUND / filename).read_text(encoding='utf-8'))
        rows = report if isinstance(report, list) else report['results']
        for row in rows:
            ident = str(row['id'])
            if ident not in allowed:
                raise ValueError('Download outside assigned missing IDs: ' + ident)
            if row.get('status') != 'downloaded':
                # Keep the original record and append the latest failure evidence.
                result = results[ident]
                result['round2_attempt'] = row
                if row.get('errors'):
                    result['errors'] = row['errors']
                continue
            expected = f'assets/media/real-heads/p{ident}.png'
            if row['local_path'] != expected:
                raise ValueError('Unexpected local image path: ' + row['local_path'])
            path = WEB / expected
            blob = path.read_bytes()
            sha = hashlib.sha256(blob).hexdigest()
            if sha != row['sha256']:
                raise ValueError('Image SHA mismatch: ' + ident)
            with Image.open(path) as img:
                img.load()
                if img.format != 'PNG' or min(img.size) < 60:
                    raise ValueError('Unexpected image format/dimensions: ' + ident)
            result = dict(results[ident])
            result.update(row)
            results[ident] = result
            added.append(ident)
    hashes = {}
    for row in results.values():
        if row.get('status') == 'downloaded':
            hashes.setdefault(row['sha256'], []).append(str(row['id']))
    duplicates = [ids for ids in hashes.values() if len(ids) > 1]
    if duplicates:
        raise ValueError('Duplicate portrait image needs identity review: ' + repr(duplicates))
    base['results'] = list(results.values())
    base['downloaded_unique'] = sum(r.get('status') == 'downloaded' for r in results.values())
    base['unavailable'] = sum(r.get('status') != 'downloaded' for r in results.values())
    base['round2_added'] = len(set(added))
    base['identity_basis'] = 'Local PL/FPL source IDs and individually documented official club/league profile evidence.'
    (PREVIOUS / 'download-audit.json').write_text(json.dumps(base, ensure_ascii=False, indent=2), encoding='utf-8')
    (ROUND / 'merge-summary.json').write_text(json.dumps({'added': len(set(added)), 'ids': sorted(set(added)), 'duplicate_images': 0}, indent=2), encoding='utf-8')
    print('Merged new verified portraits:', len(set(added)))


if __name__ == '__main__':
    main()
