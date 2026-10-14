from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf-8')
p=OUT/'pages'
for term in ['hemmings','bott','welch']:
 for f in p.glob('*'+term+'*'):
  page=f.read_text(encoding='utf-8');print(f.name)
  print(re.findall(r'<script[^>]+src=["\x27]([^"\x27]+)',page))
  urls=re.findall(r'<script[^>]+src=["\x27]([^"\x27]+)',page)
  if '--fetch' in sys.argv:
   origin={'hemmings':'https://www.avfc.co.uk','bott':'https://www.nottinghamforest.co.uk','welch':'https://www.evertonfc.com'}[term]
   for u in urls:
    if not u.startswith('/_nuxt/'):continue
    raw=read(origin+u).decode('utf-8');(p/(term+'-entry.js')).write_text(raw,encoding='utf-8')
    for pattern in ['apiEndpoint','apiBase','apiUrl','/api/','graphql','content','gamechanger']:
     snippets=[raw[max(0,m.start()-120):m.end()+180] for m in re.finditer(re.escape(pattern),raw,re.I)]
     print(pattern,snippets[:12])
    print('config',re.findall(r'.{0,90}(?:apiBase|apiEndpoint|contentApi|apiUrl|apiURL|apiDomain|apiKey|apiHost).{0,150}',page,re.I))
