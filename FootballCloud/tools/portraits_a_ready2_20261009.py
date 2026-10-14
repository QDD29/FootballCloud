from portraits_a_20261009 import *
data=rows()
seen=['Tom Edozie','Boubacar Traoré','Isaac Heath','Dominic Sadi','Sam Proctor','Bastien Meupiyou Menadjou','Reece Welch','Ronnie Hollingshead','Brandon Pouani','Alfie Pond']
for r in data:
 if r['name'] in seen and r.get('local_original_path'):
  r.update(status='visually_verified_candidate',visual_review={'date':'2026-10-09','method':'Manually view_image contact-1/2/3/4.jpg regenerated 47 originals; individually inspected source photograph','notes':'True corresponding human visible, no silhouette or crest. Parent final face crop and output-resolution review required.'},crop_suggestion='Crop sole named player face and neck; Proctor shirt should be excluded, Bastien sole player center, Tom single player at right; preserve original')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('Ready',sum(r['status']=='visually_verified_candidate' for r in data),'Originals',sum(bool(r.get('local_original_path')) for r in data))
