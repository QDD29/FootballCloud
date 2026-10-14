from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8');data=rows()
def work(r):
 if r['name'] not in ['Kadan Young','Triston Rowe']:return r
 p=(OUT/'pages'/('club-'+slug(r['name'])+'.html')).read_text(encoding='utf8')
 # The first article photograph is actually published as lazy data-src; og:image is a crest.
 urls=re.findall(r'(?:src|data-src)="(https://www\.fc-annecy\.fr/[^" ]+\.jpg)"',p)
 u=next(x for x in urls if any(s in x for s in ['dsc04659','5v7a8479']))
 old=Path(r['local_original_path']);shutil.copy2(old,old.with_name(old.stem+'-rejected-logo'+old.suffix))
 try:image(r,u,r['profile_url'],['FC Annecy official individual loan announcement, article photograph precedes named title and confirms Aston Villa origin; crest og:image rejected visually']);print(r['name'],r['size'],flush=True)
 except Exception as e:r['search_log'].append({'url':u,'result':str(e)});r.update(local_original_path=None,status='searching',visual_review='Rejected og:image is club crest');print(str(e),flush=True)
 return r
with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:data=list(pool.map(work,data))
save(data);contact()
