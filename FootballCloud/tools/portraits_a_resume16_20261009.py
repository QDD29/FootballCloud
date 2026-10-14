from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={
'Joe Knight':('https://cdn.suttonunited.net/wp-content/uploads/2026/09/11201221/Joe-Knight-240x300.webp','https://www.suttonunited.net/player/joe-knight/',['OfficialSuttonactualwebprofiletitle/altJoeKnight andpublishedURL samefilename; academyBrighton->Stevenage->Suttonchain.']),
'Callan McKenna':('https://s.yimg.com/ny/api/res/1.2/C7E0lx761iFquqZAa_cORQ--/YXBwaWQ9aGlnaGxhbmRlcjt3PTE2MjA7aD0xMDc4O2NmPXdlYnA-/https%3A/media.zenfs.com/en/manchester_evening_news_792/246c3de4821e4ecd08b2a6eca86411a5','https://uk.news.yahoo.com/teen-star-explains-why-snubbed-083143380.html',['Aactualimage_query exactarticlephoto: ManchesterEveningNews viaYahoo named17yo goalkeeperCallanMcKenna explainsBournemouthmoveJan2024 fromQueensPark; sourcePL568791 DOB22Dec2006ScotlandBournemouthkeeper officialpage agrees.'])}
for r in data:
 if r['name']=='Martin Sherif':r.update(status='requires_better_original',visual_review='Aview_image officialnewIMG_2551.JPG isbackview ofSherif21; fullheadbutfacenotvisible; unavailableportrait. Previousnamedfaceposterisretained asconfirmedreference.',next_path='Rotherhamfirstloanofficialsignedphoto or Evertonprofile.')
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:
  if r['name']=='Joe Knight':
   req=urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'});blob=urllib.request.urlopen(req,timeout=24).read();image(r,u,p,e,blob=blob)
  else:image(r,u,p,e)
  print(r['name'],r['size'],r['local_original_path'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
