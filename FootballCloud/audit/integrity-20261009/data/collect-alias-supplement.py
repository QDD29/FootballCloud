"""Read-only official profile fetcher; writes only this audit's owned data folder."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import gzip, hashlib, html, json, re, unicodedata, urllib.request, sys

OUT=Path(__file__).resolve().parent
PROJECT=OUT.parents[2]
PAGES=OUT/'official-alias-pages'; PAGES.mkdir(exist_ok=True)
reviews=json.loads((PROJECT/'audit/integrity-20261009/existing/alias-profile-reviews.json').read_text(encoding='utf-8'))
def normalized(s):
    return ''.join(c for c in unicodedata.normalize('NFKD',s).casefold() if not unicodedata.combining(c)).strip()
def fetch(row):
    item={k:row.get(k) for k in ('id','name','source_name','profile_url')}
    item.update(observedUtc=datetime.now(timezone.utc).isoformat(),reviewScope='REAL_NAME_SEARCH_ALIAS_AND_DISPLAY_ONLY',businessIdentityEstablished=False)
    try:
        req=urllib.request.Request(row['profile_url'],headers={'User-Agent':'Mozilla/5.0'})
        with urllib.request.urlopen(req,timeout=40) as response:
            raw=response.read(); item['finalUrl']=response.url
        markup=raw.decode('utf-8'); title=html.unescape(re.search(r'<title>(.*?)</title>',markup,re.S).group(1)).strip()
        code=row['id'].rsplit(':',1)[-1]
        item.update(title=title,sha256=hashlib.sha256(raw).hexdigest(),pagePath='official-alias-pages/'+code+'.html.gz')
        with gzip.open(PAGES/(code+'.html.gz'),'wb') as f: f.write(raw)
        canonical=re.search(r'<link[^>]+rel="canonical"[^>]+href="([^"]+)"',markup)
        item['canonicalUrl']=canonical.group(1) if canonical else None
        item['exactRealCodeInCanonical']=bool(canonical and '/players/'+code+'/' in canonical.group(1))
        item['aliasAtStartOfTitle']=normalized(title).startswith(normalized(row['source_name'])+' ')
        # A route/canonical ID supports a real-profile alias. It does not prove FC identity.
        item['verified']=item['exactRealCodeInCanonical'] and item['aliasAtStartOfTitle']
        item['evidence']='Official Premier League profile canonical URL uses this REAL source code; official title begins with requested common name. Full source name remains unchanged.'
        item['status']='OFFICIAL_REAL_PROFILE_ALIAS_CONFIRMED' if item['verified'] else 'REVIEW_REQUIRED'
    except Exception as e:
        item.update(verified=False,status='FETCH_FAILED',error=str(e))
    print(item['id'],item['status'],flush=True)
    return item
previous={}
if '--retry' in sys.argv and (OUT/'existing-alias-supplement.json').exists():
    previous={r['id']:r for r in json.loads((OUT/'existing-alias-supplement.json').read_text(encoding='utf-8'))['items']}
unreviewed=[r for r in reviews if not r.get('verified')]
with ThreadPoolExecutor(max_workers=2) as pool:
    fresh={r['id']:r for r in pool.map(fetch,[r for r in unreviewed if r['id'] not in previous or previous[r['id']]['status']=='FETCH_FAILED'])}
items=[fresh.get(r['id'],previous.get(r['id'])) for r in unreviewed]
for code,url,claim in [
    ('510281','https://www.mancity.com/news/mens/savinho-joins-manchester-city-63856915','Manchester City signing announcement explicitly identifies Savinho by the full name Savio Moreira de Oliveira and also uses Savio as a short form.'),
    ('560262','https://www.fclorient.bzh/joueur/eli-junior-kroupi/','FC Lorient official player profile uses Eli Junior Kroupi and Junior Kroupi on the same page, and distinguishes his father Eli. The exact REAL-code PL profile uses Junior Kroupi. This supports a display/search alias only.')]:
    item=next(r for r in items if r['id'].endswith(':'+code))
    supplement=dict(url=url,claim=claim,observedUtc=datetime.now(timezone.utc).isoformat())
    try:
        with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=40) as r: raw=r.read()
        with gzip.open(PAGES/(code+'-club.html.gz'),'wb') as f: f.write(raw)
        supplement.update(pagePath='official-alias-pages/'+code+'-club.html.gz',sha256=hashlib.sha256(raw).hexdigest())
        text=html.unescape(raw.decode('utf-8'))
        if code=='510281': valid='Savio Moreira de Oliveira' in text and 'Savinho' in text
        else: valid='Eli Junior Kroupi' in text
        supplement['claimStringsPresent']=valid
        item['verified']=bool(valid and item.get('exactRealCodeInCanonical'))
        item['status']='OFFICIAL_CLUB_AND_REAL_PROFILE_ALIAS_CONFIRMED' if item['verified'] else 'REVIEW_REQUIRED'
    except Exception as e:
        supplement['fetchError']=str(e)
        web_review_path=PAGES/(code+'-club-web-review.json')
        if web_review_path.exists():
            reviewed=json.loads(web_review_path.read_text(encoding='utf-8'))
            if reviewed.get('verified') and reviewed['url']==url and item.get('exactRealCodeInCanonical'):
                supplement.update(webReviewedEvidencePath='official-alias-pages/'+web_review_path.name,retrievalMethod=reviewed['retrievalMethod'],reviewedExcerpts=reviewed['shortExcerpts'])
                item.update(verified=True,status='OFFICIAL_CLUB_AND_REAL_PROFILE_ALIAS_CONFIRMED')
    item['supplementalEvidence']=supplement
    item['evidence']=claim
    if code=='560262':
        item['priorLocalReview']='audit/unified-data-20260928/kroupi-display-review.json'
        item['priorLocalReviewStatus']='ROOT_REVIEWED_DISPLAY_ONLY; businessIdentityConfirmed=false retained'
result=dict(observedUtc=datetime.now(timezone.utc).isoformat(),readOnly=True,input='audit/integrity-20261009/existing/alias-profile-reviews.json',inputSha256=hashlib.sha256((PROJECT/'audit/integrity-20261009/existing/alias-profile-reviews.json').read_bytes()).hexdigest(),scope='Search aliases and display names only; no FC/REAL business identity or historical team assignment inferred.',reviewCount=len(items),confirmed=sum(r['verified'] for r in items),items=items)
(OUT/'existing-alias-supplement.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
