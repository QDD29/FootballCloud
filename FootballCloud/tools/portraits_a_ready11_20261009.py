from portraits_a_20261009 import *
data=rows()
for r in data:
 if r['name'] in ['Zain Silcott-Duberry','Jenson Jones','Jaydon Jones','Michael Laffey']:
  r.update(status='visually_verified_candidate',visual_review='A actual view_image individual original2026-10-09: single corresponding named person, complete top hair and neck, clear face. Laffeynew alternative replaces clippedhero; JensonofficialJuly2026 replacesstandardprovider. No AIused.',crop_recommendation='Single central player head+neck; Laffey face native approx150px, keep complete head at x330-440 y25-190.')
 if r['name']=='Jaydon Jones':r['identity_evidence'].append('Actualweb PlaymakerStats1070937?edicao_id=222000 explicitly JaydonJones DOB2006-11-03 England, Sunderlandmidfielder; localPL571087 officialcachedpage namesJaydon; 7July2025firstprocontract, notHarrison/Jenson.')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('Ready',sum(r['status']=='visually_verified_candidate' for r in data))
