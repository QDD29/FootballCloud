from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
profiles={
'Bastien Meupiyou Menadjou':'https://www.wolves.co.uk/news/mens-first-team/20240828-gallery-meupiyou-signs-in-at-molineux/?isNative=true',
'Sam Proctor':'https://v2.shrewsburytown.com/news/2026/july/17/shrewsbury-town-snap-up-england-youth-international-goalkeeper-sam-proctor',
'Isaac Heath':'https://www.cambridgeunited.com/news/heath-joins-ranks',
'Dominic Sadi':'https://www.carlisleunited.co.uk/news/dominic-sadi-joins-united',
}
def work(r):
 if r['name']=='Tom Edozie':
  try:
   old=Path(r['local_original_path']);shutil.copy2(old,old.with_name(old.stem+'-previous-celebration'+old.suffix))
   image(r,'https://www.wolves.co.uk/media/v3fhqqzh/tom-edozie-first-pro-contract-1920x1080.jpg','https://www.wolves.co.uk/news/academy/20240814-edozie-pens-first-professional-contract/',['Wolves official individually named first professional contract announcement 2024-08-14; Thomas/Tom Edozie born 2006-05-18, Wolves; FC26 ID remains separately namespaced'])
  except Exception as e:r['search_log'].append({'result':str(e)})
  return r
 if r['name'] not in profiles:return r
 url=profiles[r['name']]
 try:
  page=html.unescape(read(url).decode('utf8')).replace('\\/','/')
  (OUT/'pages'/('batch2-'+slug(r['name'])+'.html')).write_text(page,encoding='utf8')
  imgs=re.findall(r'<img[^>]+>',page)
  hits=[]
  for tag in imgs:
   if any(w.lower() in tag.lower() for w in r['name'].split()) or 'Meupiyou Signing1' in tag:
    hits.append(tag)
  meta=[t for t in re.findall(r'<meta[^>]+>',page) if 'og:image' in t]
  print(r['name'],json.dumps({'img':hits[:8],'meta':meta[:3]},ensure_ascii=False),flush=True)
  r['search_log'].append({'url':url,'result':'Source page fetched, candidate img tags retained in saved HTML'})
 except Exception as e:r['search_log'].append({'url':url,'result':str(e)});print(r['name'],str(e),flush=True)
 return r
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:data=list(pool.map(work,data))
save(data)
