from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
base=ROOT/'audit/integrity-20261009/verification-final-release/teams'
team_ids=[1,2,3,4,6,7,8,11,14,17]
notes={
 '1-1.jpg':'All single corresponding people; complete visible hair/head, ears, face and neck. Dark background studio photos retain full outline.',
 '1-2.jpg':'All portraits visible, no placeholder or clipped head/neck observed.',
 '2-1.jpg':'All full head and neck; Darko is corresponding single foreground portrait.',
 '2-2.jpg':'Mateo action half-side portrait smaller native face but clear human complete head/neck. Other portraits complete.',
 '3-1.jpg':'Jaden Dixon crop cuts left afro edge; original independently opened and existing rect compared. Other portraits, including Harrison and Alexei, complete.',
 '3-2.jpg':'All portraits complete, Josh action portrait complete with safe background.',
 '4-1.jpg':'All complete. Adam Harrison training photo less sharp than studio images but face and whole head visible.',
 '4-2.jpg':'Sam Alabi dark room photo exposes whole head and neck; no adjacent face in crop. Other portraits complete.',
 '6-1.jpg':'Callum, Rowswell and Souza standardized named portraits complete; all other head/neck visible.',
 '6-2.jpg':'Tye Hall action side-view has smaller soft native face but whole hair/head/chin/neck; other portraits complete.',
 '6-3.jpg':'Both Yusuf and Yves full head/neck with top margin visible.',
 '7-1.jpg':'Bradley official standard replacement clear and complete. Alysson/George and other portraits complete.',
 '7-2.jpg':'Kadan, Ben/Rhys/Leon/TJ and Sam full hair/head/neck; Ronnie lower native detail but full head/neck.',
 '7-3.jpg':'All four full head/neck. Yasin native match background includes distant spectators above main player, no adjacent foreground face; main player clearly distinct.',
 '8-1.jpg':'All studio/source portraits complete; no wrong adjacent person or placeholder observed.',
 '8-2.jpg':'All complete hair/head/neck, including full long hairstyles and new academy portraits.',
 '11-1.jpg':'Ebere, Bates and latest Sherif full head/neck complete and clearly visible. Malik named source also complete.',
 '11-2.jpg':'All full head/neck visible; Roman smaller action head but complete.',
 '14-1.jpg':'All complete; action photographs full head/neck and no neighboring face.',
 '14-2.jpg':'Laffey replacement full hair top and neck, Danns dynamic hair complete, Figueroa full head/neck. All other portraits visible.',
 '17-1.jpg':'Forest academy dynamic portraits full head/neck, including Jimmy and Lamin; all other portraits visible.',
 '17-2.jpg':'Zyan dynamic official portrait complete afro edge and neck; all portraits visible.'}
teams=[]
for tid in team_ids:
 roster=base/(str(tid)+'-roster.json');players=json.loads(roster.read_text(encoding='utf8'))
 pages=[]
 for p in sorted(base.glob(str(tid)+'-*.jpg'),key=lambda p:int(p.stem.split('-')[1])):
  pages.append({'file':str(p),'sha256':hashlib.sha256(p.read_bytes()).hexdigest(),'size':list(Image.open(p).size),'visual_method':'A actual view_image full page, 2026-10-09','finding':notes[p.name],'status':'requires_crop_fix' if p.name=='3-1.jpg' else 'visually_reviewed'})
 teams.append({'team_id':tid,'roster_count':len(players),'roster_path':str(roster),'roster_sha256':hashlib.sha256(roster.read_bytes()).hexdigest(),'pages':pages})
report={'reviewer':'portraits_a','date':'2026-10-09','scope':'Numeric team ID order first ten teams, all 22 pages; rendered final crop contact sheets, distinct from original photo source audits.','team_ids':team_ids,'teams':teams,'page_count':sum(len(t['pages']) for t in teams),'roster_entries':sum(t['roster_count'] for t in teams),'blocking_findings':[{'id':'REAL:PL:PLAYER:499731','name':'Jaden Dixon','page':'3-1.jpg','finding':'Existing rect [592,21,640,715] clips left afro outline; original independently viewed. Suggested approximate [425,0,650,760] requires parent crop implementation and refreshed page visual check.'}],'nonblocking_quality_observations':['Adam Harrison, Ronnie Hollingshead, Tye Hall and Mateo action photos have lower detail than studio headshots, but corresponding full head/chin/neck remain visible.','Yasin Ozcan photo contains distant stadium spectators in background above main player; no nearby foreground face overlaps his head.'],'result':'requires_jaden_crop_fix'}
(OUT/'final-team-review.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
print('Pages',report['page_count'],'rosterentries',report['roster_entries'])
