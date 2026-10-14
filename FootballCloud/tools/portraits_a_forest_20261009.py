from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
specs={'Aaron Bott':('6c4c67c0-a851-11f1-8735-f5659f329ad4.webp','/teams/b-team/aaron-bott'),'Keehan Willows':('f1686e90-a84c-11f1-8735-f5659f329ad4.webp','/teams/b-team/keehan-willows'),'Archie Whitehall':('19393ba0-a84f-11f1-8735-f5659f329ad4.webp','/teams/b-team/archie-whitehall'),'Luis Eduardo Soares da Silva':('4aba0320-ca34-11f0-9cb3-b1dad19c38c6.png','/teams')}
data=rows();evidence=[]
for r in data:
 if r['name'] not in specs:continue
 key,path=specs[r['name']];oldsize='160x160' if r['name']=='Luis Eduardo Soares da Silva' else '2400x1350'
 published='https://images.gc.nffcservices.co.uk/fit-in/'+oldsize+'/'+key
 u=published if oldsize!='160x160' else published.replace('/160x160/','/2400x2400/')
 ev='CUA browser official Forest /teams tab B TEAM explicitly names '+r['name']+' with same img alt and profile link '+path+'; exact published image UUID bound to that named card.'
 if r['name']=='Luis Eduardo Soares da Silva':ev='CUA browser official Forest /teams mens Loaned Out explicitly names Cuiabano Defender loaned Vasco de Gama until31/12/2026; image next to name same UUID. Full-name alias Luis Eduardo Soares da Silva verified CBF source613238 and Botafogo signing announcement, stable REAL PL560441 separately retained.'
 evidence.append({'name':r['name'],'profile_url':'https://www.nottinghamforest.co.uk'+path,'published_src':published,'download_src':u,'identity_evidence':ev})
 try:image(r,u,'https://www.nottinghamforest.co.uk'+path,[ev]);print(r['name'],r['size'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
(OUT/'forest-dom-evidence-20261009.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf8')
save(data);contact()
