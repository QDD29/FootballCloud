from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
p=OUT/'final-team-review.json';r=json.loads(p.read_text(encoding='utf8'))
resolved=r.pop('blocking_findings')
for t in r['teams']:
 for page in t['pages']:
  if Path(page['file']).name!='3-1.jpg':continue
  page.update(sha256=hashlib.sha256(Path(page['file']).read_bytes()).hexdigest(),status='visually_reviewed',finding='A actual view_image refreshed final 3-1.jpg after parent updated Jaden Dixon rect to [425,0,650,680]. Left and right afro outline now included, complete visible head/chin/neck, no adjacent person. Other 23 portraits remain unchanged and complete.',visual_method='A actual view_image full refreshed page, 2026-10-09; prior original PNG and crop rect independently compared.')
r.update(blocking_findings=[],resolved_findings=[dict(x,resolution='Parent rect [425,0,650,680], final page regenerated and A independently viewed full page, left afro outline restored; resolved.') for x in resolved],result='visually_reviewed_no_blocking_findings')
p.write_text(json.dumps(r,ensure_ascii=False,indent=2),encoding='utf8')
print('Final A teams',len(r['teams']),'pages',r['page_count'],'entries',r['roster_entries'],'holds',len(r['blocking_findings']))
