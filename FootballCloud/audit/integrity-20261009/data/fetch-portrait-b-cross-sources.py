"""Fetch only page text for independently auditing B's profile/image binding."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime,timezone
import json,urllib.request,urllib.parse,gzip,hashlib,re,html,sys
OUT=Path(__file__).resolve().parent; pages=OUT/'portrait-b-cross-source-pages'; pages.mkdir(exist_ok=True)
j=json.loads((OUT/(sys.argv[1] if len(sys.argv)>1 else 'portraits-b-source-precheck.json')).read_text(encoding='utf-8'))
def fetch(row):
    url=row['profileUrl']; code=row['system_id'].rsplit(':',1)[-1]
    result=dict(system_id=row['system_id'],url=url,observedUtc=datetime.now(timezone.utc).isoformat())
    try:
        with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=30) as r: raw=r.read(); result['finalUrl']=r.url
        text=html.unescape(raw.decode('utf-8',errors='replace')); base=urllib.parse.unquote(urllib.parse.urlparse(row['imageUrl']).path).rsplit('/',1)[-1]
        hits=list(re.finditer(re.escape(base),text)); title=re.search(r'<title[^>]*>(.*?)</title>',text,re.S)
        with gzip.open(pages/(code+'.html.gz'),'wb') as f: f.write(raw)
        result.update(pagePath='portrait-b-cross-source-pages/'+code+'.html.gz',sha256=hashlib.sha256(raw).hexdigest(),title=html.unescape(title.group(1)).strip() if title else None,imageAssetFound=bool(hits),imageContexts=[text[max(0,m.start()-160):m.end()+220] for m in hits[:3]],nameFound=row['name'].lower() in text.lower())
    except Exception as e: result['error']=str(e)
    print(code,'asset',result.get('imageAssetFound'),'title',result.get('title'),'error',result.get('error'),flush=True)
    return result
targets=[r for r in j['items'] if not any(p['imageAssetFound'] for p in r['localPages'])]
with ThreadPoolExecutor(max_workers=2) as pool: results=list(pool.map(fetch,targets))
destination='portraits-b-cross-source-fetches-'+sys.argv[1].split('-')[-1] if len(sys.argv)>1 else 'portraits-b-cross-source-fetches.json'
(OUT/destination).write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
