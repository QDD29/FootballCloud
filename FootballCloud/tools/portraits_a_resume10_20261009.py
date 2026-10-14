from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={'Martin Sherif':('https://cdn.port-vale.co.uk/sites/default/files/styles/cc_2000x1125/public/2026-02/455bfbae-9a75-4770-a46f-5df078645d82.JPG?h=8abcec71&itok=uA7JUi1h','https://www.port-vale.co.uk/news/martin-sherif-valiant','Official PortVale Martin Sherif is a Valiant announcement names Everton loanee, image alt Martin Sherif; parent retained source HTML root-sources/sherif.html and exact srcset2000 URL.'),'Coby Ebere':('https://images.gc.evertonfcservices.co.uk/fit-in/3200x3200/879ed5d0-5b45-11f0-b8f8-f78656522baf.webp','https://www.evertonfc.com/news/2025/july/08/young-winger-signs-new-two-year-deal-with-everton/','Parent actual official Everton DOM evidence root-sources/ebere-dom.json names Coby Ebere, aged19 bornGermany, two yearcontract8July2025, exact published image UUID same.')}
for r in data:
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:image(r,u,p,[e]);print(r['name'],r['size'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
