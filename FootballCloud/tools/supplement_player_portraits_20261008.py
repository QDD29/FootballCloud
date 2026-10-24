"""Download missing official PL portraits by local PL/FPL source ID, never names.

Original data is read-only. Existing FC display mappings remain first priority.
Run with the workspace Python (Pillow installed); network access is required.
"""
import concurrent.futures
import csv
import hashlib
import io
import json
from pathlib import Path
import re
import sys
import urllib.error
import urllib.request
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT.parent / '原始数据/英超现实数据/英超2025-26真实数据'
ASSETS = ROOT / 'football-portal/src/main/webapp/assets'
AUDIT = ROOT / 'audit/media/20261008-portraits'
OUT = ASSETS / 'media/real-heads'

def catalog():
    players = {}
    for path in sorted((DATA / 'pl_stats').glob('*/players_stats/*.csv')):
        for row in csv.DictReader(path.open(encoding='utf-8-sig')):
            players[row['playerId']] = {'id': row['playerId'], 'name': row['playerName'], 'evidence': 'PL playerId', 'source': str(path.relative_to(DATA))}
    path = DATA / 'fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv'
    for row in csv.DictReader(path.open(encoding='utf-8-sig')):
        ident = row['player_code']
        players[ident] = {'id': ident, 'name': row['first_name'] + ' ' + row['second_name'], 'evidence': 'FPL player_code (= PL source ID)', 'source': str(path.relative_to(DATA))}
    return players

def download(player):
    result = dict(player)
    target = OUT / ('p' + player['id'] + '.png')
    errors = []
    sizes = ('250x250', '110x140') if '--legacy' in sys.argv else ('500x500', '110x140')
    for size in sizes:
        url = (f"https://resources.premierleague.com/premierleague/photos/players/{size}/p{player['id']}.png" if '--legacy' in sys.argv else f"https://resources.premierleague.com/premierleague25/photos/players/{size}/{player['id']}.png")
        try:
            request = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
            with urllib.request.urlopen(request, timeout=18) as response:
                blob = response.read(3_000_000)
            with Image.open(io.BytesIO(blob)) as im:
                im.load()
                width, height = im.size
                if im.format != 'PNG' or width < 90 or height < 90:
                    raise ValueError('Unexpected image format/dimensions')
                rgba = im.convert('RGBA')
                if not rgba.getbbox():
                    raise ValueError('Empty image')
            target.write_bytes(blob)
            result.update(status='downloaded', url=url, local_path=target.relative_to(ASSETS.parent).as_posix(), sha256=hashlib.sha256(blob).hexdigest(), width=width, height=height, bytes=len(blob))
            return result
        except Exception as error:
            errors.append(f'{size}: {error}')
    result.update(status='unavailable', errors=errors)
    return result

def main():
    AUDIT.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    players = catalog()
    mapping_text = (ASSETS / 'media-display-map.js').read_text(encoding='utf-8')
    mapped = set(re.findall(r'"REAL:PL:PLAYER:(\d+)": "GAME:FC26:PLAYER:\d+"', mapping_text))
    missing = [players[key] for key in sorted(set(players) - mapped)]
    old_results = []
    if '--retry' in sys.argv:
        old = json.loads((AUDIT / 'download-audit.json').read_text(encoding='utf-8'))
        old_results = [row for row in old['results'] if row['status'] == 'downloaded']
        done = {row['id'] for row in old_results}
        missing = [row for row in missing if row['id'] not in done]
    results = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=4 if '--retry' in sys.argv else 8) as pool:
        for result in pool.map(download, missing):
            results.append(result)
            if len(results) % 40 == 0:
                print(f'Processed {len(results)}/{len(missing)}; downloaded {sum(r["status"] == "downloaded" for r in results)}', flush=True)
    results += old_results
    hashes = {}
    for result in results:
        if result['status'] == 'downloaded':
            hashes.setdefault(result['sha256'], []).append(result)
    duplicates = [group for group in hashes.values() if len(group) > 1]
    for group in duplicates:
        for result in group:
            result['status'] = 'duplicate_image_requires_review'
    summary = {'universe': len(players), 'existing_fc_mapped': len(mapped), 'initial_missing': len(results), 'downloaded_unique': sum(r['status'] == 'downloaded' for r in results), 'unavailable': sum(r['status'] == 'unavailable' for r in results), 'duplicate_images': sum(len(g) for g in duplicates), 'identity_basis': 'Exact PL/FPL source IDs; no FC ID/name inference; URLs are official Premier League CDN.', 'image_note': 'Provider-controlled portraits; shirts are historical image content, not current squad evidence.', 'results': results}
    (AUDIT / 'download-audit.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps({k: v for k, v in summary.items() if k != 'results'}, ensure_ascii=False), flush=True)

if __name__ == '__main__':
    main()
