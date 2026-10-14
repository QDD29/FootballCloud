from portraits_a_20261009 import *
data=rows()
NOTES={
'Tom Edozie':'Official individually named Wolves debut report; two-player lead image, crop left celebrating young Wolves player after source individual corroboration',
'Darko Churlinov':'Official Schalke individual signing article; crop central person between two club staff, original group signing photograph',
'Alfie Brooks':'Official Telford two-signing announcement; composite image requires goalkeeper Alfie on right to be corroborated against individual photo before use',
'Temple Ojinnaka':'Official named first professional contract announcement; crop right shirt-holding young player, club director at left',
'Nehemiah Oriola':'Brighton official individual contract announcement; crop seated sole player, expected identical same-person GAME/REAL originals',
'James Rowswell':'Spurs exact official player 499716 profile; expected identical same-person GAME/REAL originals',
'Isaac Hayden':'Newcastle named image and individual article; crop sole clapping player',
}
for r in data:
 if not r.get('local_original_path'):continue
 if r['name']=='Brandon Pouani':
  r['rejected_candidate']={'path':r['local_original_path'],'reason':'Contact page 3 manually viewed; burgundy silhouette, not human photo'}
  r.update(local_original_path=None,status='searching',visual_review='rejected_placeholder',next_path='Burnley official signing interview or former club academy portrait');continue
 if r['name']=='Alfie Brooks':
  r.update(status='requires_identity_review',visual_review=NOTES[r['name']]);continue
 r.update(status='visually_verified_candidate',visual_review={'date':'2026-10-09','method':'view_image contact-1/2/3.jpg; manually inspected human photo, no logo or silhouette','notes':NOTES.get(r['name'],'True person visible; source individually names player; parent final face crop review required')})
 r['crop_suggestion']=NOTES.get(r['name'],'Crop main sole player face and neck from retained original; avoid enlargement if face detail insufficient')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf-8')
print('Ready',sum(r['status']=='visually_verified_candidate' for r in data),'Remaining',sum(not r.get('local_original_path') for r in data))
