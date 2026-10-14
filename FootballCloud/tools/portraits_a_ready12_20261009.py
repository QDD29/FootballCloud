from portraits_a_20261009 import *
data=rows()
for r in data:
 if r['name']=='Harrison Dudziak':r.update(status='visually_verified_candidate',visual_review='A actualview_image1024x880original: single clearlynamedHarrison underArsenalcrest, completefullhairtop+neck, veryclearface; watermarkretainedunaltered inoriginal creditGettyImages/DavidPrice.',attribution='Getty Images / David Price via Jeorge Bird Arsenal Youth; original watermark retained; no reuse license asserted.',crop_recommendation='Singleplayer completehead+neck, nativeclear. OriginalretainsGettywatermark.')
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('Ready',sum(r['status']=='visually_verified_candidate' for r in data))
