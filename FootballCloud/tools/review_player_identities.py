"""Read-only identity review against public PL and EA profile metadata.

Produces evidence for review. Never creates CONFIRMED rows or activates releases.
"""
import hashlib
import html
import json
import re
import unicodedata
from pathlib import Path
from urllib.parse import quote
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
FOLDER = ROOT / '.runtime/player-identity-review'


def normalize(value):
    value = unicodedata.normalize('NFD', value).lower().replace('ø', 'o').replace('ł', 'l').replace('ß', 'ss')
    return ' '.join(''.join(c if c.isalnum() else ' ' for c in value if unicodedata.category(c) != 'Mn').split())


def profile(url):
    with urlopen(Request(url, headers={'User-Agent': 'FootballCloud academic identity review'}), timeout=25) as response:
        raw = response.read(131072)
        address, status = response.url, response.status
    text = raw.decode('utf-8', errors='strict')
    title = re.search(r'<title[^>]*>(.*?)</title>', text, re.S | re.I)
    canonical = re.search(r'<link[^>]+rel=["\']canonical["\'][^>]+href=["\']([^"\']+)', text, re.I)
    return {'url': url, 'resolvedUrl': address, 'httpStatus': status,
            'canonical': html.unescape(canonical.group(1)) if canonical else None,
            'title': html.unescape(title.group(1)).strip() if title else '',
            'prefixSha256': hashlib.sha256(raw).hexdigest(), 'prefixBytes': len(raw)}


def review(candidate):
    result = dict(candidate)
    real, game = candidate['real'][0], candidate['game'][0]
    slug = quote(normalize(game['name']).replace(' ', '-'))
    urls = ['https://www.premierleague.com/en/players/' + real['id'].split(':')[-1] + '/' + slug + '/career',
            'https://www.ea.com/games/ea-sports-fc/ratings/player-ratings/' + slug + '/' + game['id'].split(':')[-1]]
    try:
        evidence = [profile(url) for url in urls]
        name = normalize(game['name'])
        # Names alone remain insufficient. Both authoritative ID pages must name
        # the player, and the PL title must corroborate the FC club as well.
        valid = (len(name.split()) >= 2 and normalize(real['name']) == name
                 and all(e['httpStatus'] == 200 and normalize(e['title']).startswith(name + ' ') for e in evidence)
                 and normalize(game['team']) in normalize(evidence[0]['title'])
                 and any(normalize(t) == normalize(game['team']) for t in real.get('teams', []))
                 and 'premier league' in normalize(evidence[0]['title'])
                 and 'player ratings' in normalize(evidence[1]['title']))
        result.update(status='PUBLIC_METADATA_CORROBORATED' if valid else 'NEEDS_REVIEW', officialEvidence=evidence)
    except Exception as error:
        result.update(status='NEEDS_REVIEW', errorType=type(error).__name__, httpStatus=getattr(error, 'code', None))
    return result


def main():
    source = json.loads((FOLDER / 'candidates.json').read_text(encoding='utf-8'))
    output = FOLDER / 'official-review.json'
    existing = json.loads(output.read_text(encoding='utf-8')) if output.exists() else {'items': []}
    done = {r['real'][0]['id']: r for r in existing['items']}
    remaining = [r for r in source['candidates'] if r['real'][0]['id'] not in done]
    for index, result in enumerate(map(review, remaining), 1):
        done[result['real'][0]['id']] = result
        report = {'items': list(done.values()), 'note': 'Public metadata corroboration only; final review precedes publication.'}
        output.write_bytes((json.dumps(report, ensure_ascii=False, indent=2) + '\n').encode('utf-8'))
        if index % 20 == 0:
            print('Reviewed ' + str(len(done)) + ' / ' + str(len(source['candidates'])), flush=True)
        if result.get('httpStatus') in (403, 429):
            print('Official source refused further requests; stopped without retry.', flush=True)
            break
    print(json.dumps({'reviewed': len(done), 'corroborated': sum(r['status'] == 'PUBLIC_METADATA_CORROBORATED' for r in done.values()),
                      'needsReview': sum(r['status'] != 'PUBLIC_METADATA_CORROBORATED' for r in done.values())}), flush=True)


if __name__ == '__main__':
    main()
