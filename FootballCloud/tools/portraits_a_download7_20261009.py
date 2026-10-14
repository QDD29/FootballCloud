from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={
'Dominic Sadi':('https://cdn.carlisleunited.co.uk/sites/default/files/styles/cc_2000x1125/public/2024-08/untitled-2_2.png?h=b97e23e0&itok=apCQLNhA','https://www.carlisleunited.co.uk/news/dominic-sadi-speaks-after-joining-united','Carlisle official interview 22August2024, Dominic Sadi age20 Bournemouth loan, individually captioned DOM SADI image published srcset2000'),
'Lino da Cruz Sousa':('https://cdn.bristolrovers.co.uk/sites/default/files/styles/cc_2000_scale/public/2024-08/Sousa2.jpg?itok=i_K2OohH','https://www.bristolrovers.co.uk/news/lino-sousa-joins-rovers-season-long-loan','Bristol Rovers official named signing article, Lino Sousa aged 19 on loan from Aston Villa, formerly Arsenal and Plymouth; inline image alt Lino Sousa observed srcset2000'),
'Alfie Pond':('https://b2947192.assetcdn.net/2.0/2947192/wp-content/uploads/2026/07/20260626_New-Signing_0094-web.jpg?lossy=1&strip=1&webp=1','https://chesterfield-fc.co.uk/news/fourth-summer-signing-as-pond-arrives','Official Chesterfield permanent signing announcement, names Alfie Pond from Wolverhampton Wanderers aged 22, Exeter origin and Crewe loan. Lead image alt 20260626_New Signing_0094 web'),
'Garang Kuol':('https://1742741114.rsc.cdn77.org/articles/2025/08/29/16-54-26/DZ9_6473.webp','https://sparta.cz/en/novinky/44148-garang-kuol-joins-sparta','Official Sparta signing announcement names Australian Garang Kuol aged 20 from Newcastle; selected article lead image published in saved article HTML'),
'Travis Patterson':('https://www.fc-annecy.fr/thumbnails/media85/rc/q4Ew61xL/thumbnails/media85/rc/FgmpTm5R/uploads/65a0e86251d26/siteweb.jpg','https://www.fc-annecy.fr/news/fiche-actualite/travis-patterson-prete-au-fca-698b014edb60a','Official FC Annecy 2026-02-12 individually named Villa loan announcement Travis Patterson age20 English left back 1.78m; lead image data-src published in retained article HTML')}
for r in data:
 if r['name']=='Alexei Rojas':
  u='https://fcf.com.co/wp-content/uploads/2025/10/GUIA-DE-MEDIOS-MIUNDIAL-S20-8-de-octubre-.pdf'
  image(r,u+'#page=59&embedded-image-xref=691',u+'#page=59',['Official Colombian Football Federation 2025 U20 media guide PDF page59; middle portrait caption ALEXEI ROJAS, ARSENAL F.C. (ENG), born 28/09/2005 in Basildon England, 184cm. Manual page review ties only middle green keeper to Alexei, different from Luis Mena/Jordan Garcia.'],blob=(OUT/'originals/fcf-page59-xref691.jpeg').read_bytes())
  r['source_pdf_original_path']=str(OUT/'pages/fcf-u20-media-original.pdf')
  r['source_pdf_sha256']=hashlib.sha256((OUT/'pages/fcf-u20-media-original.pdf').read_bytes()).hexdigest()
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:
  if r.get('local_original_path'):
   old=Path(r['local_original_path']);shutil.copy2(old,old.with_name(old.stem+'-previous-'+slug(r['name'])+old.suffix))
  image(r,u,p,[e]);print(r['name'],r['size'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
