from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf-8')
s=(OUT/'pages'/'hemmings-entry.js').read_text(encoding='utf8')
i=s.find('LazyProfileRoot=');print(s[i:i+250])
u=re.search(r'LazyProfileRoot=.+?import\("([^"]+)"',s).group(1)
b=read('https://www.avfc.co.uk/_nuxt/'+u[2:]).decode('utf8');(OUT/'pages'/'avfc-profileroot.js').write_text(b,encoding='utf8');print(b[:18000])
