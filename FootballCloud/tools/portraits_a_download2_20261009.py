from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
def work(r):
 if r['name'] not in ['Isaac Heath','Dominic Sadi','Sam Proctor','Bastien Meupiyou Menadjou']:return r
 p=(OUT/'pages'/('batch2-'+slug(r['name'])+'.html')).read_text(encoding='utf8')
 if r['name']=='Isaac Heath':
  u=re.search(r'https://cdn\.cambridgeunited\.com[^" ]+cc_2000_scale[^" ]+DSC00881[^" ]+',p).group();profile='https://www.cambridgeunited.com/news/heath-joins-ranks';ev='Official Isaac Heath signing photo alt caption, 2026-06-15 permanent signing from Everton; named age21 and Accrington prior loan'
 elif r['name']=='Dominic Sadi':
  u=re.search(r'https://cdn\.carlisleunited\.co\.uk[^" ]+cc_2000x1125[^" ]+',p).group();profile='https://www.carlisleunited.co.uk/news/dominic-sadi-joins-united';ev='Official Carlisle individually named Dominic Sadi loan signing from Bournemouth, 2024-08-21 age20, lead img alt Dom Sadi'
 elif r['name']=='Sam Proctor':
  u=re.search(r'<meta property="og:image" content="([^"]+)',p).group(1);profile='https://v2.shrewsburytown.com/news/2026/july/17/shrewsbury-town-snap-up-england-youth-international-goalkeeper-sam-proctor';ev='Official Shrewsbury individually named Sam Proctor, loan from Aston Villa age19 England youth goalkeeper; individual lead contract photo'
 else:
  u=re.search(r'https://www\.wolves\.co\.uk/media/ksiobncm/meupiyou-signing1\.jpg\?width=1000[^" ]+',p).group();profile='https://www.wolves.co.uk/news/mens-first-team/20240828-gallery-meupiyou-signs-in-at-molineux/?isNative=true';ev='Official Wolves Bastien Meupiyou signing gallery 2024-08-29, age18 Nantes defender; gallery caption Meupiyou Signing1; full surname alias corroborated by FA transfer transactions'
 try:image(r,u,profile,[ev,'Local PL exact profile sourceID '+r['sourceIDs']['source_id']+' remains distinct from club source']);print(r['name'],r['size'],flush=True)
 except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(r['name'],str(e),flush=True)
 return r
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:data=list(pool.map(work,data))
save(data);contact()
