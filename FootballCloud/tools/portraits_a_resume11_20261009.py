from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={'Martin Sherif':('https://cdn.port-vale.co.uk/sites/default/files/styles/cc_2000x1125/public/2026-02/455bfbae-9a75-4770-a46f-5df078645d82.JPG?h=8abcec71&itok=uA7JUi1h','https://www.port-vale.co.uk/news/martin-sherif-valiant','Official PortVale Martin Sherif announcement names Everton loanee; alt Martin Sherif; published srcset in root-sources/sherif.html.'),'Callum Bates':('https://images.gc.evertonfcservices.co.uk/fit-in/2400x2400/924dde60-60b1-11f0-b80d-8f2214280d22.webp','https://www.evertonfc.com/news/2025/july/14/new-two-year-contract-for-midfielder/','Parent actual Everton DOM root-sources/bates-dom.json names Callum Bates, 19 year old Everton U21 midfielder signing2 yearcontract14July2025, published imageUUID.')}
for r in data:
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:image(r,u,p,[e]);print(r['name'],r['size'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
