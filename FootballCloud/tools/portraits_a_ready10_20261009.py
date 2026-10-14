from portraits_a_20261009 import *
data=rows()
for r in data:
 if r['name'] in ['Coby Ebere','Callum Bates']:
  r.update(status='visually_verified_candidate',visual_review='A actual view_image full original 2026-10-09: single named player, full top hair and neck, clear native face, no other person; source binding official actual DOM parent snapshot.',crop_recommendation='Central single seated player; retain full top hair and neck.')
 if r['name']=='Martin Sherif':r.update(status='requires_better_original',visual_review='A actual view_image: official PortVale graphic cuts top head and left face border; not ready.',next_path='Try original Drupal file or another official Everton/PortVale photo; current reference confirmed person but not full head.')
 if r['name']=='Michael Laffey':r.update(status='requires_better_original',visual_review='B independent actual original view: highest hair tips extend above source top edge; find original full composition.',next_path='Liverpool official full original or alternative image.')
save(data)
ready=[r for r in data if r['status']=='visually_verified_candidate']
(OUT/'ready-manifest.json').write_text(json.dumps(ready,ensure_ascii=False,indent=2),encoding='utf8')
proof={'source':'Actual browser DOM read by A before pause; retained verbatim facts in PAUSE_CHECKPOINT.md, no new source request','profile_url':'https://www.avfc.co.uk/news/2024/april/05/hemmings-signs-pro-contract/','heading':'HEMMINGS SIGNS PRO CONTRACT','date':'5 APRIL24','body_fact':'George Hemmings first professional contract; January2024 joined Academy from NottinghamForest; Under18midfielder','image_alt':'Hemmings signs pro contract','image_currentSrc':'https://images.gc.avfcservices.co.uk/fit-in/3200x3200/c9f89cb0-f32f-11ee-8a4b-15e8b160c6e7.webp','system_id':'GAME:FC26:PLAYER:82350','identity_namespace_note':'FC26 source82350 is not PremierLeagueID; binding to named Villa announcement.'}
(OUT/'hemmings-dom-evidence-20261009.json').write_text(json.dumps(proof,ensure_ascii=False,indent=2),encoding='utf8')
print('Ready',len(ready))
