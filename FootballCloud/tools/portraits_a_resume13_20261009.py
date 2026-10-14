from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={
'Jenson Jones':('https://images.gc.safcservices.com/fit-in/2400x2400/4f6af220-7548-11f1-9535-1bcb74e7019f.webp','https://www.safc.com/news/2026/july/01/jenson-jones-signs-new-contract/',['Parent actualofficialSunderland DOM root-sources/jenson-new-contract-dom.json headingJensonnewcontract1July2026, namedfull-backU21->firstteam PL232356, exactimageALT/currentSrcbinding.']),
'Joe Knight':('https://cdn.suttonunited.net/wp-content/uploads/2026/09/11201221/Joe-Knight-240x300.webp','https://www.suttonunited.net/player/joe-knight/',['Actualwebopen officialSuttonplayerprofile namesJoeKnight, imagealtJoeKnight linkexactpublished240x300webp, textBrightonU12academy->Stevenage->Suttonloan8September2026; oldsnapshotBrightonPL567121 distinctcurrentteam.']),
'Michael Laffey':('https://images.ctfassets.net/rm6ms1yxue4m/2JNY0TgOtqcUIyq20cE4u1/cb1f7933629f5ea01ac6eb6348574c7b/michael-laffey-liverpool-fc-131025.jpg','https://www.liverpoolfc.com/teams/academy/michael-laffey',['Official individuallynamedAcademyMichaelLaffeypage published alternative namedphoto exactfilename131025.jpg. PL514515 current source; croppedhero retained.'])}
for r in data:
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:
  if r.get('local_original_path'):
   old=Path(r['local_original_path']);shutil.copy2(old,OUT/'originals'/(old.stem+'-previous-resume13'+old.suffix))
  image(r,u,p,e);print(r['name'],r['size'],r['local_original_path'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
