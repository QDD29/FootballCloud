from portraits_a_20261009 import *
from html.parser import HTMLParser
class Tags(HTMLParser):
 def __init__(self):super().__init__();self.imgs=[];self.metas=[]
 def handle_starttag(self,tag,attrs):
  a=dict(attrs)
  if tag=='img':self.imgs.append(a)
  if tag=='meta' and a.get('property') in ['og:image','og:title']:self.metas.append(a.get('content'))
sys.stdout.reconfigure(encoding='utf8')
specs={'joe-profile':'https://www.suttonunited.net/player/joe-knight/','zain-profile':'https://rochdaleafc.co.uk/zain-silcott-duberry/','zain-interview':'https://rochdaleafc.co.uk/silcott-duberry-talks-goal-and-debut-at-tranmere/','zain-media':'https://rochdaleafc.fansnetwork.co.uk/news/66498/silcott-duberry-signs-after-trial','harrison-bundesliga':'https://www.bundesliga.com/en/player/harrison-dudziak','callan-afcb':'https://www.afcb.co.uk/news/club-news/cherries-sign-young-keeper-mckenna/','harrison-profile':'https://www.arsenal.com/academy/players/harrison-dudziak'}
specs={'zain-olympiacos':'https://www.olympiacos.org/2025/09/10/o-zein-silkot-ntioumperi-ston-olympiako/','callan-bbc':'https://www.bbc.co.uk/sport/football/articles/c20q4l3dzn2o','harrison-yahoo':'https://ca.sports.yahoo.com/news/arsenal-19yo-leaves-loan-112000107.html','harrison-bundesliga':'https://www.bundesliga.com/en/player/harrison-dudziak'}
specs={'sherif-milestone':'https://www.port-vale.co.uk/news/martin-sherif-becomes-vales-1500th-player','callan-sky':'https://www.skysports.com/football/player/199425/callan-mckenna','callan-fox':'https://www.foxsports.com/soccer/callan-mckenna-player'}
specs={'sherif-rotherham':'https://www.themillers.co.uk/news/2025/august/18/everton-loanee-sherif-is-in-town-/'}
def one(item):
 key,u=item
 try:
  blob=read(u);(OUT/'pages'/(key+'.html')).write_bytes(blob); parser=Tags();parser.feed(blob.decode('utf8','ignore'))
  imgs=parser.imgs
  metas=parser.metas
  portraits=list(dict.fromkeys(re.findall(r'https://[^"<>\s\\]+portrait_1080_1920[^"<>\s\\]+',blob.decode('utf8','ignore'))))
  return {'key':key,'url':u,'imgs':imgs,'og':metas,'portraits':portraits}
 except Exception as e:return {'key':key,'url':u,'error':str(e)}
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
 for r in pool.map(one,specs.items()):print(json.dumps(r,ensure_ascii=False),flush=True)
