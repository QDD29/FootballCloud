from portraits_a_20261009 import *
from portraits_a_explicit_20261009 import EXPLICIT
sys.stdout.reconfigure(encoding='utf-8')
FORCE={'Boubacar Traoré':('https://www.wolves.co.uk/news/mens-first-team/20220901-gallery-traore-secures-deadline-day-loan-to-wolves/?isnative=true','https://www.wolves.co.uk/media/26581/traore-signing1.jpg?width=1000&height=564&quality=80&v=1d95c14fc6d67b0','Exact image and 1000x564 srcset observed in saved official signing gallery; individual caption names Mali midfielder joining from Metz')}
SPECS['Alfie Pond']='https://crewe.nub.news/news/local-sport/crewe-complete-first-2026-signing-as-another-defender-departs-284058'
SPECS['Brayden Clarke']='https://www.arsenal.com/news/young-gun-brayden-clarke?page=3'
SPECS['Alexei Rojas']='https://www.arsenal.com/news/alexei-rojas-signs-professional-contract-0'
SPECS['Harrison Dudziak']='https://www.arsenal.com/fixture/under-18/2024-Feb-17/southampton-u18-2-2-under-18-match-report'
def run(r):
 if r['name'] in FORCE:
  p,u,e=FORCE[r['name']]
  try:
   r['previous_small_original']={k:r[k] for k in ['local_original_path','size','image_url','sha256']};image(r,u,p,[e]);print(r['name'],'larger image',r['size'],flush=True)
  except Exception as e:print(r['name'],e,flush=True)
 elif not r.get('local_original_path'):
  if r['name'] in EXPLICIT:
   p,u,e=EXPLICIT[r['name']]
   try:image(r,u,p,[e]);print(r['name'],r['size'],flush=True)
   except Exception as err:r['search_log'].append({'url':u,'result':str(err)})
  if not r.get('local_original_path'):club(r)
 return r
if __name__=='__main__':
 data=rows()
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:data=list(pool.map(run,data))
 save(data);print('Images',sum(bool(r['local_original_path']) for r in data))
