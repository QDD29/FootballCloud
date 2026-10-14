"""Read-only independent page fetches for A media provenance gaps."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime,timezone
import json,urllib.request,urllib.parse,gzip,hashlib,re,html
OUT=Path(__file__).resolve().parent; pages=OUT/'portrait-a-cross-source-pages'; pages.mkdir(exist_ok=True)
m=json.loads((OUT/'portraits-a-review-input.json').read_text(encoding='utf-8-sig'))
pre=json.loads((OUT/'portraits-a-source-precheck.json').read_text(encoding='utf-8'))
gaps={r['system_id'] for r in pre['items'] if not r['sourcePagesWithImage']}
def fetch(row):
    code=row['system_id'].rsplit(':',1)[-1]; url=row['profile_url']
    result=dict(system_id=row['system_id'],url=url,observedUtc=datetime.now(timezone.utc).isoformat())
    try:
        with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=25) as r: raw=r.read(); result['finalUrl']=r.url
        text=html.unescape(raw.decode('utf-8',errors='replace')); base=urllib.parse.unquote(urllib.parse.urlparse(row['image_url']).path).rsplit('/',1)[-1]
        hits=list(re.finditer(re.escape(base),text)); title=re.search(r'<title[^>]*>(.*?)</title>',text,re.S)
        with gzip.open(pages/(code+'.html.gz'),'wb') as f: f.write(raw)
        result.update(pagePath='portrait-a-cross-source-pages/'+code+'.html.gz',sha256=hashlib.sha256(raw).hexdigest(),title=html.unescape(title.group(1)).strip() if title else None,imageAssetFound=bool(hits),imageContexts=[text[max(0,x.start()-160):x.end()+220] for x in hits[:3]],nameFound=row['name'].lower() in text.lower())
    except Exception as e: result['error']=str(e)
    print(code,result.get('imageAssetFound'),result.get('title'),result.get('error'),flush=True)
    return result
targets=[r for r in m if r['system_id'] in gaps and not r['profile_url'].split('#')[0].endswith('.pdf')]
with ThreadPoolExecutor(max_workers=2) as pool: results=list(pool.map(fetch,targets))
(OUT/'portraits-a-cross-source-fetches.json').write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
