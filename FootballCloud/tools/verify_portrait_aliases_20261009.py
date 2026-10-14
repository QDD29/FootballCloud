"""Verify existing display aliases on exact PL source-ID profile pages."""
import concurrent.futures,html,json,re,unicodedata,urllib.request
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'audit/integrity-20261009/existing'
rows=json.loads((OUT/'summary.json').read_text(encoding='utf-8'))['alias_reviews']
def norm(s):return re.sub(r'[^a-z0-9]','',unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode().lower())
def verify(r):
    pid=r['id'].rsplit(':',1)[-1];slug=re.sub(r'[^a-z0-9]+','-',unicodedata.normalize('NFKD',r['source_name']).encode('ascii','ignore').decode().lower()).strip('-')
    url=f'https://www.premierleague.com/en/players/{pid}/{slug}/overview';cache=OUT/('profile-'+pid+'.html')
    result={**r,'profile_url':url,'reviewer':'root','verified_date':'2026-10-09'}
    try:
        if cache.exists():text=cache.read_text(encoding='utf-8')
        else:
            req=urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'})
            with urllib.request.urlopen(req,timeout=18) as response:text=response.read(2000000).decode('utf-8')
            cache.write_text(text,encoding='utf-8')
        title=html.unescape(re.search(r'<title>(.*?)</title>',text,re.S).group(1))
        result.update(title=title,source_id_in_page=bool(re.search(r'data-player-id=[\"\']'+pid+r'[\"\']',text)))
        result['verified']=norm(r['source_name']) in norm(title) and result['source_id_in_page']
        result['evidence']='Exact PL source ID in profile markup and FC display name in official page title' if result['verified'] else 'Profile requires manual review'
    except Exception as e:result.update(verified=False,error=str(e))
    return result
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:results=list(pool.map(verify,rows))
(OUT/'alias-profile-reviews.json').write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'total':len(results),'verified':sum(r['verified'] for r in results),'pending':[{'id':r['id'],'name':r['name'],'title':r.get('title'),'error':r.get('error')} for r in results if not r['verified']]},ensure_ascii=True))
