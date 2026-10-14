from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
SPECS.update({
'Isaac Heath':'https://www.cambridgeunited.com/news/heath-joins-ranks',
'Coby Ebere':'https://www.bbc.co.uk/sport/articles/cyxnqweg3p6o',
'Lino da Cruz Sousa':'https://www.pafc.co.uk/news/argyle-sign-lino-sousa',
'Triston Rowe':'https://www.fc-annecy.fr/news/fiche-actualite/triston-rowe-prete-au-fc-annecy',
'Zain Silcott-Duberry':'https://rochdaleafc.co.uk/zain-silcott-duberry/',
'Callum Bates':'https://www.premierleague.com/ar/news/4358923',
})
data=rows()
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:data=list(pool.map(lambda r:club(r) if r['name'] in ['Isaac Heath','Coby Ebere','Lino da Cruz Sousa','Triston Rowe','Zain Silcott-Duberry','Callum Bates'] else r,data))
save(data);print('Images',sum(bool(r['local_original_path']) for r in data))
