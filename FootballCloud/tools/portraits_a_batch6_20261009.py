from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
SPECS.update({'Brayden Clarke':'https://faw.cymru/news/brayden-clarke-ready-for-historic-third-euro-finals-with-cymru/','Garang Kuol':'https://sparta.cz/en/novinky/44148-garang-kuol-joins-sparta','Alexei Rojas':'https://www.arsenal.com/academy/players/alexei-rojas','Harrison Dudziak':'https://www.arsenal.com/academy/players/harrison-dudziak','Joe Knight':'https://www.suttonunited.net/official-knight-joins-on-loan/'})
names=list(SPECS)[-1:]
names=['Brayden Clarke','Garang Kuol','Alexei Rojas','Harrison Dudziak','Joe Knight']
data=rows()
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:data=list(pool.map(lambda r:club(r) if r['name'] in names else r,data))
save(data);contact()
