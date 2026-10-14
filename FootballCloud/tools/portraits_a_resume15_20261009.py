from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
for r in data:
 if r['name'] in ['Zain Silcott-Duberry','Jenson Jones','Jaydon Jones']:r['crop_recommendation']='Single central person retain full hair top, both ears, chin and neck; clear reference original.'
 if r['name']!='Martin Sherif':continue
 u='https://cdn.port-vale.co.uk/sites/default/files/styles/cc_2000x1125/public/2026-02/IMG_2551.JPG?h=d277dcd9&itok=q14AZ0ni'
 try:
  old=Path(r['local_original_path']);shutil.copy2(old,OUT/'originals'/(old.stem+'-previous-sherif-poster'+old.suffix))
  image(r,u,'https://www.port-vale.co.uk/news/martin-sherif-becomes-vales-1500th-player',['OfficialPortVale17Feb2026namesMartinSherifEvertonloanee1500thclubplayer; actualHTMLA/pages/sherif-milestone.html imagealtMartinSherif IMG_2551.JPG exactpublishedsrcset2000. PL536241 separateID.']);print(r['name'],r['size'],flush=True)
 except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(str(e),flush=True)
save(data)
(OUT/'ready-manifest.json').write_text(json.dumps([r for r in data if r['status']=='visually_verified_candidate'],ensure_ascii=False,indent=2),encoding='utf8')
contact()
