from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
names=['Harrison Dudziak','Alexei Rojas','Josh Nichols']
data=rows()
for r in data:
 if r['name'] not in names:continue
 u='https://www.arsenal.com/academy/players/'+slug(r['name'])
 try:
  doc=html.unescape(read(u).decode('utf8'))
  (OUT/'pages'/('arsenal-retry-'+slug(r['name'])+'.html')).write_text(doc,encoding='utf8')
  us=list(dict.fromkeys(re.findall(r'https://assets.arsenal.com/prod/images/portrait_1080_1920/[^"<>\s\\]+',doc)))
  matched=[x for x in us if r['name'].split()[-1].lower() in x.lower()]
  print(r['name'],json.dumps(matched),flush=True)
  r['search_log'].append({'url':u,'result':'Read profile full portrait URLs','published_image_urls':matched})
  if r['name']=='Harrison Dudziak' and len(matched)==1:image(r,matched[0],u,['Official Arsenal current academy profile names Harrison Dudziak; photo URL filename same surname, source stable REAL PL499173 retained.'])
 except Exception as e:r['search_log'].append({'url':u,'result':str(e)});print(r['name'],str(e),flush=True)
save(data)
