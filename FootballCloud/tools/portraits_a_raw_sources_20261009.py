from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
for r in data:
 if r['name']=='Martin Sherif':
  u='https://cdn.port-vale.co.uk/sites/default/files/2026-02/455bfbae-9a75-4770-a46f-5df078645d82.JPG'
 elif r['name']=='Michael Laffey':
  u='https://images.ctfassets.net/rm6ms1yxue4m/1t6PE5Xal8Xatpwv3L56wv/a169c28a957e14e70b500bfae4e4ee6a/michael-laffey-hero-image.jpg'
 elif r['name']=='Zain Silcott-Duberry':
  u='https://www.fansnetwork.co.uk/images/news/46765.jpg'
 else:continue
 try:
  if r.get('local_original_path'):
   old=Path(r['local_original_path']);shutil.copy2(old,OUT/'originals'/(old.stem+'-previous-rawreview'+old.suffix))
  image(r,u,r['profile_url'] if r['name']!='Zain Silcott-Duberry' else 'https://rochdaleafc.fansnetwork.co.uk/news/66498/silcott-duberry-signs-after-trial',r['identity_evidence'] if r['name']!='Zain Silcott-Duberry' else ['Named Rochdale signing story Silcott-Duberry28July2026, source credit ActionImagesReuters; official current Rochdale profileDOB09July2005Hackney, Chelsea/Bournemouth/Olympiacos/SWFC chain matches source PL530121. Actual page og:image46765.jpg.'])
  print(r['name'],r['size'],r['local_original_path'],flush=True)
 except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(r['name'],str(e),flush=True)
save(data);contact()
