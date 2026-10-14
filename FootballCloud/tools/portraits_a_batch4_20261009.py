from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
SPECS.update({'Justin Hanks':'https://www.solihullmoorsfc.co.uk/moors-secure-the-signing-of-justin-hanks','Luis Eduardo Soares da Silva':'https://botafogo.com.br/noticias/bem-vindo-cuiabano'})
data=rows()
with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:data=list(pool.map(lambda r:club(r) if r['name'] in ['Justin Hanks','Luis Eduardo Soares da Silva'] else r,data))
save(data);contact()
