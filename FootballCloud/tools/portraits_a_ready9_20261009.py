from portraits_a_20261009 import *
data=rows()
for r in data:
 if r['name'] not in ['Aaron Bott','Keehan Willows','Archie Whitehall','Luis Eduardo Soares da Silva']:continue
 r.update(status='visually_verified_candidate',visual_review={'date':'2026-10-09','method':'Manual view_image four originals individually after named official browser DOM binding','notes':'Clear single actual player, full top of head and neck. Bott/Willows blue keeper kit, Archie red Forest kit, Cuiabano dyed light hair red Forest kit.'},crop_suggestion='Crop sole face with complete hair/top margin and neck; square1350 sources for academy trio, 1920x2400 Cuiabano.')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
p=OUT/'forest-dom-evidence-20261009.json';ev=json.loads(p.read_text(encoding='utf8'))
ev.extend([{'name':'Jimmy Sinclair','page_url':'https://www.nottinghamforest.co.uk/teams','selected_tab':'Tab B TEAM','profile_url':'https://www.nottinghamforest.co.uk/teams/b-team/jimmy-sinclair','img_alt':'Jimmy Sinclair','published_src':'https://images.gc.nffcservices.co.uk/fit-in/2400x1350/73100af0-a84f-11f1-8735-f5659f329ad4.webp','method':'CUA browser DOM named card and img attributes actually read'}, {'name':'Lamin Sillah','page_url':'https://www.nottinghamforest.co.uk/teams','selected_tab':'Tab B TEAM','section':'Loaned Out','position':'Forward','loan_club':'Gillingham','loan_until':'30/06/2027','published_src':'https://images.gc.nffcservices.co.uk/fit-in/160x160/be1db690-768d-11f0-b6cf-2ddef2f871f1.jpg','method':'CUA DOM names Lamin Sillah next to image; direct readonly img parent text LaminSillahForward'}])
p.write_text(json.dumps(ev,ensure_ascii=False,indent=2),encoding='utf8')
print('ready',sum(r['status']=='visually_verified_candidate' for r in data))
