from portraits_a_20261009 import *
data=rows()
for r in data:
 if r['name']=='Callan McKenna':
  r.update(status='visually_verified_candidate',visual_review='A actualview_image810x539JPEG: onecorrespondingpersonBournemouth keepertracksuit bygoalpost, fullhairtopears chinandneck, nativefaceapprox170px clear.',attribution='Manchester Evening News via Yahoo; original public interview image retained unchanged; no reuse license asserted.',crop_recommendation='Singlecentralstandingplayer fullheadneck approx x330-470 y20-230.')
 if r['name'] in ['Joe Knight','Callan McKenna']:
  proof={'system_id':r['system_id'],'method':'Actualwebread and picturelinkobserved viaweb; normal publicdownload urllib then actualview_image by A','profile_url':r['profile_url'],'image_url':r['image_url'],'identity_evidence':r['identity_evidence'],'local_original_path':r['local_original_path'],'sha256':r['sha256'],'visual_review':r['visual_review']}
  if r['name']=='Joe Knight':proof.update(title='Joe Knight - Sutton United Football Club',image_alt='Joe Knight',published_image_link='https://cdn.suttonunited.net/wp-content/uploads/2026/09/11201221/Joe-Knight-240x300.webp',body='Brightonacademy->Stevenage->Suttonloan8September2026; officialcurrentnamedprofile.')
  else:proof.update(title='Teen star explains why he snubbed Manchester United transfer and joined Bournemouth',image_query='Callan McKenna Bournemouth headshot',image_query_article_caption='17yearold goalkeeperCallanMcKenna choseBournemouthJanuary2024 and explainsdecision; MediaManchesterEveningNewsviaYahoo',official_identity_profile='https://www.premierleague.com/en/players/568791/callan-mckenna/overview',date_of_birth='2006-12-22',official_identity='BournemouthU21 goalkeeperScotland, actualwebsameexactPLID/name/DOB.')
  (OUT/(slug(r['name'])+'-observed.json')).write_text(json.dumps(proof,ensure_ascii=False,indent=2),encoding='utf8')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('Ready',sum(r['status']=='visually_verified_candidate' for r in data),'originals',sum(bool(r.get('local_original_path')) for r in data))
