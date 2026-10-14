from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
specs={'Bradley Burrowes':('https://images.gc.avfcservices.co.uk/fit-in/160x160/d73e4bf0-adc6-11f1-9c6f-0527f590e562.png','Browser Villa /teams Under21 Loaned Out DOM directly names Brad Burrowes loaned Wigan, img alt Burrowes. GAME FC26 Bradley Burrowes local row Villa, public Bradley DOB2008-03-04 retained independently. Request same published key through same site documented fit-in size transform at2400 to preserve original source resolution.'),'Kadan Young':('https://images.gc.avfcservices.co.uk/fit-in/160x160/137f4ce0-7b86-11f1-8064-0b2b3bacfba0.png','Browser Villa /teams Under21 Loaned Out DOM names Kadan Young loaned Annecy, img alt Young; stable source remains REAL PL537403.'),'Travis Patterson':('https://images.gc.avfcservices.co.uk/fit-in/2400x1350/d12f2c50-b737-11f1-b30d-1b2c00b8b350.webp','Browser Villa /teams Under21 links /teams/u21/travispatterson, img data-uw-rm-alt-original Travis Patterson; exact published src retained.')}
data=rows()
for r in data:
 if r['name'] not in specs:continue
 u,e=specs[r['name']]
 if '/160x160/' in u:u=u.replace('/160x160/','/2400x2400/')
 try:
  if r.get('local_original_path'):
   old=Path(r['local_original_path']);shutil.copy2(old,old.with_name(old.stem+'-previous-before-villa'+old.suffix))
  image(r,u,'https://www.avfc.co.uk/teams',[e]);print(r['name'],r['size'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
