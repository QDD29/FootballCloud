from portraits_a_20261009 import *
import shutil
data=rows()
for r in data:
 if r['name']=='Dominic Sadi':
  old=Path(r['local_original_path']);shutil.copy2(old,old.with_name(old.stem+'-previous-clipped-interview'+old.suffix))
  image(r,'https://cdn.carlisleunited.co.uk/sites/default/files/2024-08/untitled-2_2.png','https://www.carlisleunited.co.uk/news/dominic-sadi-speaks-after-joining-united',['Official Carlisle 22August2024 interview names Dominic Sadi aged20 Bournemouth midfielder loan. Article image alt DOM SADI. Original Drupal public file1350x800, unlike published cropped2000x1125 derivative, retains complete hair/top and neck.'],blob=(OUT/'originals/dominic-sadi-carlisle-full-interview.png').read_bytes())
 if r['name'] in ['Dominic Sadi','Travis Patterson']:
  r.update(status='visually_verified_candidate',visual_review={'date':'2026-10-09','method':'Manual view_image complete original individually','notes':'Full hair/head and neck visible. Sadi raw1350x800 original restores top margin cropped away by website derivative. Travis600x600 official Villa standard portrait complete.'},crop_suggestion='Crop single complete head/neck; Sadi keep small original top margin, Travis transparent600px standard portrait.')
save(data);contact()
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('ready',sum(r['status']=='visually_verified_candidate' for r in data))
