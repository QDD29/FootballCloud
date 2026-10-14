from portraits_a_20261009 import *
data=rows(); b=json.loads((OUT.parent/'portraits_b/ready-manifest.json').read_text(encoding='utf8'))['entries']
for r in data:
 if r['name']=='Bradley Burrowes':
  src=next(x for x in b if x['name']==r['name'])
  image(r,src['image_url'],src['profile_url'],['Wikimedia Commons named photograph page178527853 explicitly Bradley Burrowes Aston Villa U21 match; independently reviewed B source evidence copied, FC26 original name Bradley Burrowes and Villa recorded separately; public DOB2008-03-04 corroborates youth identity'],Path(src['local_original_path']).read_bytes())
  r['sourceIDs']['official_pl_player_id']='645618';r['public_identity']={'birth_date':'2008-03-04','name':'Bradley Burrowes','club':'Aston Villa','identity_profile':src['profile_url']};r['license']=src['license'];r['attribution']=src['attribution']
 if r['name']=='Alysson':
  path=ROOT/'football-portal/src/main/webapp/assets/media/real-heads/p653481.png'
  image(r,'https://resources.premierleague.com/premierleague25/photos/players/500x500/653481.png','https://www.avfc.co.uk/news/2026/january/01/signing-who-is-alysson-/',['Historical exact FPL/PL source ID653481 original names Alysson Edward Franco da Rocha dos Santos; official Villa Who is Alysson article confirms full name, Brazilian, DOB2006-05-05, Villa signing and184cm approximately6ft1; FC26 original name Alysson/Villa/height184 retained under separate GAME82968 namespace; no business identity merge'],path.read_bytes())
  r['sourceIDs']['official_pl_player_id']='653481';r['public_identity']={'birth_date':'2006-05-05','nationality':'Brazil','full_name':'Alysson Edward Franco da Rocha dos Santos','identity_profile':r['profile_url']}
 if r['name']=='Kadan Young':
  r['rejected_candidate']={'path':r['local_original_path'],'reason':'Official article lead image visually depicts a different bearded light-skinned player; source-image mismatch, cannot accept'}
  r.update(local_original_path=None,status='searching',visual_review='Rejected conflicting source image',next_path='Official Villa/Antwerp/Reading independently captioned Kadan photo')
 if r['name'] in ['Triston Rowe','Justin Hanks']:
  r.update(status='visually_verified_candidate',visual_review={'date':'2026-10-09','method':'view_image updated contact3/4 actual photographs','notes':'Single player visible in individual official contract article. Photo matches named signing. Parent final crop review.'},crop_suggestion='Crop sole named player centered face and neck, exclude held shirt/scarf')
save(data);contact()
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
