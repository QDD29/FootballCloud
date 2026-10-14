from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf-8')
for r in rows():
    if r['name'] in ['Boubacar Traoré','Jaden Dixon','Alfie McNally']:print(r['name'],r['profile_url'],r['image_url'],r['identity_evidence'])
for name in ['george-hemmings','jaden-dixon','boubacar-traore','alfie-mcnally']:
    p=OUT/'pages'/('club-'+name+'.html')
    if not p.exists():continue
    page=p.read_text(encoding='utf-8');print(name,'title=',re.findall(r'<title[^>]*>(.*?)</title>',page,re.S));print('scripts',re.findall(r'<script[^>]*src="([^"]+)',page)[-8:]);print('Name count',page.lower().count(name.split('-')[-1]));print('page state',re.findall(r'.{0,70}(?:apiBaseUrl|pageSlug|pageId|route|404|Not found|not found|\.gc\.avfcservices).{0,100}',page)[-18:])
