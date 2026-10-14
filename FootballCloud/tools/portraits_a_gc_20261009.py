from portraits_a_20261009 import *
from urllib.parse import urlparse,quote
sys.stdout.reconfigure(encoding='utf-8')
def run(r):
 if r.get('local_original_path'):return r
 p=SPECS.get(r['name'],'')
 if not any(x in p for x in ['avfc.co.uk','evertonfc.com','nottinghamforest.co.uk','qpr.co.uk']):return r
 page=OUT/'pages'/('club-'+slug(r['name'])+'.html')
 if not page.exists():return r
 raw=page.read_text(encoding='utf-8'); m=re.search(r'servicesURL:"([^"]+)"',raw)
 if not m:return r
 domain=m.group(1); path=urlparse(p).path.strip('/'); name=path.split('/')[-1]
 # Actual public SDK FootballWeb.getPlayerBySlug / NewsWeb.getBySlug seen in saved entry JS.
 api='https://pages.cms.web.gc.'+domain+'/v2/?fullPath='+quote('/'+path+'/') if '/players/' in p else 'https://news.cms.web.gc.'+domain+'/v1/byslug?postSlug='+quote(path)
 try:
  b=read(api);(OUT/'pages'/('gc-'+slug(r['name'])+'.json')).write_bytes(b)
  d=json.loads(b);print(r['name'],json.dumps(d,ensure_ascii=False)[:2200],flush=True)
  r['search_log'].append({'url':api,'result':'Public GET response saved; endpoint observed in official JS','fields':list(d)})
 except Exception as e:r['search_log'].append({'url':api,'result':str(e)});print(r['name'],str(e),flush=True)
 return r
if __name__=='__main__':
 data=rows()
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:data=list(pool.map(run,data))
 save(data)
