from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
profiles={'Alfie Pond':'https://chesterfield-fc.co.uk/news/fourth-summer-signing-as-pond-arrives','Dominic Sadi':'https://www.carlisleunited.co.uk/news/dominic-sadi-speaks-after-joining-united','Travis Patterson':'https://www.fc-annecy.fr/news/fiche-actualite/travis-patterson-prete-au-fca-698b014edb60a'}
def work(r):
 if r['name'] not in profiles:return r
 u=profiles[r['name']]
 try:
  p=html.unescape(read(u).decode('utf8')).replace('\\/','/')
  (OUT/'pages'/('batch7-'+slug(r['name'])+'.html')).write_text(p,encoding='utf8')
  tags=re.findall('<img[^>]+>',p)
  print(r['name'],json.dumps([t for t in tags if any(w.lower() in t.lower() for w in r['name'].split()) or 'media85' in t][:8],ensure_ascii=False),flush=True)
  print('META',json.dumps([t for t in re.findall('<meta[^>]+>',p) if 'og:image' in t]),flush=True)
 except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(r['name'],str(e),flush=True)
 return r
data=rows()
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:data=list(pool.map(work,data))
save(data)
