from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
for r in data:
 if r['name']=='Joe Knight':r.update(status='visually_verified_candidate',visual_review='Aactualview_image official240x300Suttonstandardportrait: completehairtop/ears/chin/neck; singlecorrespondingpersonwearingSutton19loanfromStevenage explicitlywritten; face~90px, limitednativebutclear.',crop_recommendation='Wholehead+neck approx x80-157 y8-137; avoidexcessenlargement. Official240x300native.')
 if r['name']!='Callan McKenna':continue
 u='https://s.yimg.com/ny/api/res/1.2/C7E0lx761iFquqZAa_cORQ--/YXBwaWQ9aGlnaGxhbmRlcjt3PTE2MjA7aD0xMDc4O2NmPXdlYnA-/https%3A/media.zenfs.com/en/manchester_evening_news_792/246c3de4821e4ecd08b2a6eca86411a5'
 try:
  req=urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'});blob=urllib.request.urlopen(req,timeout=24).read();image(r,u,'https://uk.news.yahoo.com/teen-star-explains-why-snubbed-083143380.html',['Actualimage_query namedManchesterEveningNews/Yahooarticle Callan17Bournemouthkeeper explainschosenclubJan2024; samePL568791DOB22Dec2006 fromQueensPark;imageactualsearchlink.'],blob=blob);print('Callan',r['size'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(str(ex),flush=True)
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
print('Ready',sum(r['status']=='visually_verified_candidate' for r in data));contact()
