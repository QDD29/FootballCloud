from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
for r in data:
 if r['name']=='Travis Patterson':
  u='https://images.gc.avfcservices.co.uk/fit-in/600x600/d12f2c50-b737-11f1-b30d-1b2c00b8b350.png'
  try:
   old=Path(r['local_original_path']);shutil.copy2(old,old.with_name(old.stem+'-previous-annecy-clipped'+old.suffix))
   image(r,u,'https://www.avfc.co.uk/teams/u21/travispatterson',['Browser official Villa profile explicitly names Travis Patterson, England, academy since U9, August2024 contract, MKDons January loan and Annecy second half2025/26; img alt Travis Patterson Profile Image observed src600x600. Stable REAL PL534836 kept independently.']);print(r['name'],r['size'],flush=True)
  except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(str(e),flush=True)
 if r['name']=='Dominic Sadi':
  u='https://cdn.carlisleunited.co.uk/sites/default/files/2024-08/untitled-2_2.png'
  try:
   blob=read(u);(OUT/'originals/dominic-sadi-carlisle-full-interview.png').write_bytes(blob);print('Sadi original',Image.open(io.BytesIO(blob)).size,flush=True)
  except Exception as e:print('Sadi original',str(e),flush=True)
save(data);contact()
