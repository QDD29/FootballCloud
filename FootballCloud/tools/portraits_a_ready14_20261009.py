from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
r=next(r for r in data if r['system_id']=='REAL:PL:PLAYER:536241')
p=Path(r['local_original_path'])
assert p.suffix=='.webp'
assert Image.open(p).size==(3200,1600)
r.update(sha256=hashlib.sha256(p.read_bytes()).hexdigest(),status='visually_verified_candidate',visual_review='A actual view_image original 3200x1600 Rotherham signing graphic: single Martin Sherif in red shirt; full hair top, ears, face and neck visible, clear large native face. Parent and B independently viewed same original and passed complete head/neck.',crop_recommendation='Central single player complete head and neck. Parent independently selected normalized crop x=.29,y=0,w=.27,h=.97; final crop separately reviewed by parent.')
r['identity_evidence']=['Official Rotherham named article 18 August 2025: Martin Sherif, Everton Under-21 loan to Rotherham; actual named headline/body plus exact hero image UUID 635a4c30-7c52-11f0-a9a8-ed074d0fc2d5 observed in saved root-sources/sherif-rotherham-dom.json.','Local official PL exact source ID 536241 and Martin Sherif/Everton record; PL ID and Rotherham image UUID retained separately, no cross-source numeric inference.']
r['source_evidence_path']=str(ROOT/'audit/integrity-20261009/root-sources/sherif-rotherham-dom.json')
r['search_log'].append({'url':r['profile_url'],'result':'New complete Rotherham official original replaces earlier Port Vale clipped poster/back view. A actual visual review passed; original SHA-256 refreshed.'})
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps({'ready':sum(r['status']=='visually_verified_candidate' for r in data),'Sherif':r['sha256'],'Brooks_manifest':str(OUT/'results.json')},ensure_ascii=False))
