from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
SPECS.update({'Reece Welch':'https://www.fgr.co.uk/news/welch-joins-on-season-long-loan/','Ronnie Hollingshead':'https://kltown.co.uk/news/2026/06/08/new-signing-ronnie-hollingshead','Kadan Young':'https://www.fc-annecy.fr/news/fiche-actualite/kadan-young-prete-au-fca'})
names=['Reece Welch','Ronnie Hollingshead','Kadan Young']
data=rows()
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:data=list(pool.map(lambda r:club(r) if r['name'] in names else r,data))
save(data);contact()
