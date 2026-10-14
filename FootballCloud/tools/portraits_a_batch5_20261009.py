from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
SPECS.update({'Joe Knight':'https://www.suttonunited.net/official-knight-joins-on-loan/','Lino da Cruz Sousa':'https://www.bristolrovers.co.uk/news/lino-sousa-joins-bristol-rovers-loan'})
data=rows()
for r in data:
 if r['name'] in ['Joe Knight','Lino da Cruz Sousa','Zain Silcott-Duberry','Coby Ebere','Garang Kuol','Callan McKenna']:
  if r['name']=='Coby Ebere':SPECS[r['name']]='https://www.bbc.co.uk/sport/articles/cyxnqweg3p6o'
  r=club(r);print(r['name'],r['size'],flush=True)
save(data);contact()
