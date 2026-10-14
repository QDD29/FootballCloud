from portraits_a_20261009 import *
FACTS={
'Kaden Rodney':('2004-10-07','England','https://www.cpfc.co.uk/teams/first-team/midfielder/kaden-rodney/',None),
'Callum Olusesi':('2007-03-11','England','https://www.tottenhamhotspur.com/player/499726/callum-olusesi','499726'),
'Tom Edozie':('2006-05-18','England','https://www.wolves.co.uk/news/mens-first-team/20260218-edozie-you-dream-of-moments-like-this/?isNative=true',None),
'Shumaira Mheuka':('2007-10-20','England','https://www.chelseafc.com/en/teams/profile/shumaira-mheuka',None),
'Harry Howell':('2008-04-20','England','https://www.brightonandhovealbion.com/pages/en/player-detail-statistics-midfielder/597320','597320'),
'Rio Cardines':('2006-07-01','Trinidad and Tobago','https://www.cpfc.co.uk/teams/first-team/rio-cardines/',None),
'Nehemiah Oriola':('2007-06-11',None,'https://www.brightonandhovealbion.com/media-article/mft-mu21-nehemiah-oriola-new-contract-june-2026',None),
'James Rowswell':('2006-07-13','England','https://www.tottenhamhotspur.com/player/499716/james-rowswell/biography','499716'),
'George Hemmings':('2007-03-04','England','https://www.avfc.co.uk/news/2024/april/05/hemmings-signs-pro-contract/',None),
'Bendito Mantato':('2008-01-25','England','https://www.manutd.com/en/teams/men-u19s/bendito-mantato',None),
'Souza':('2006-06-16','Brazil','https://www.tottenhamhotspur.com/player/616221/-souza/overview','616221'),
'Jesse Derry':('2007-06-30','England','https://www.chelseafc.com/en/teams/profile/jesse-derry',None),
}
data=rows();tasks={t['system_id']:t for t in TASKS}
for r in data:
 if not r['system_id'].startswith('GAME:'):continue
 r['sourceIDs']['source_namespace']='GAME:FC26'
 r['identity_evidence']=[e for e in r['identity_evidence'] if not ('PL source ID' in e or 'PL local record' in e)]
 t=tasks[r['system_id']];raw=t['game_raw'];r['identity_evidence'].append('FC26 original row: playerid='+raw['playerid']+', player_name='+raw['player_name']+', team_name='+raw['team_name']+'; FC ID is separate from all official league/club IDs')
 r['game_identity_fields']={k:raw.get(k) for k in ['playerid','player_name','team_name','birthdate','nationality','height','preferredposition1']}
 if r['name'] in FACTS:
  dob,nat,url,plid=FACTS[r['name']];r['public_identity']={'birth_date':dob,'nationality':nat,'identity_profile':url,'additional_reference':'https://en.wikipedia.org/wiki/'+r['name'].replace(' ','_')}
  r['identity_evidence'].append('Official individually named club page plus FC original name and club corroborated; public date of birth '+dob+' recorded. Raw FC birthdate/nationality encodings retained without guessing their interpretation; no business-identity merge')
  if plid:r['sourceIDs']['official_club_player_id']=plid
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf-8')
