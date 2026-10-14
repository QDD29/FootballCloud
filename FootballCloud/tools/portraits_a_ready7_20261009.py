from portraits_a_20261009 import *
data=rows()
for r in data:
 if r['name'] in ['Bradley Burrowes','Kadan Young','Alexei Rojas','Lino da Cruz Sousa','Garang Kuol']:
  r.update(status='visually_verified_candidate',visual_review={'date':'2026-10-09','method':'Manual view_image each original individually, plus FCF PDF full page59 for portrait attribution','notes':'Complete head and neck visible, clear named corresponding player, no placeholder. Bradley replaced blurred Commons shot with Villa standard individual portrait. Garang selected article lead facing up, not signing head-down picture.'},crop_suggestion='Crop sole named player full head and neck; originals retained. Lino scarf behind head can remain.')
 if r['name']=='Lino da Cruz Sousa':r['profile_url']='https://www.bristolrovers.co.uk/news/lino-sousa-joins-bristol-rovers-loan'
 if r['name'] in ['Dominic Sadi','Alfie Pond','Travis Patterson']:
  r.update(status='requires_better_original',visual_review={'date':'2026-10-09','method':'Manual view_image original or parent original review','notes':'Hair/top of head clipped in current source; keep outside ready until complete-head replacement.'},next_path='Alternative official individual portrait/full original source')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('ready',sum(r['status']=='visually_verified_candidate' for r in data))
