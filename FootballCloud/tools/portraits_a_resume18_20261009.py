from portraits_a_20261009 import *
import shutil
data=rows();r=next(r for r in data if r['name']=='Martin Sherif')
u='https://images.gc.rotherhamunitedfcservices.co.uk/fit-in/3200x3200/635a4c30-7c52-11f0-a9a8-ed074d0fc2d5.webp'
try:
 old=Path(r['local_original_path']);shutil.copy2(old,OUT/'originals'/(old.stem+'-previous-backview'+old.suffix))
 image(r,u,'https://www.themillers.co.uk/news/2025/august/18/everton-loanee-sherif-is-in-town-/',['ParentactualRotherhamofficialDOM root-sources/sherif-rotherham-dom.json namedMartinSherif ToffeesUnder21loan18August2025, exactheroalt/UUIDbound. PL536241exactlocalfullnameEverton, sourceIDs keptseparate.']);print('Sherif',r['size'],r['local_original_path'],flush=True)
except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(str(e),flush=True)
save(data);contact()
