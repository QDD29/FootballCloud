from portraits_a_20261009 import *
import importlib.util
sys.stdout.reconfigure(encoding='utf8')
print('fitz',bool(importlib.util.find_spec('fitz')),'pypdf',bool(importlib.util.find_spec('pypdf')),flush=True)
u='https://fcf.com.co/wp-content/uploads/2025/10/GUIA-DE-MEDIOS-MIUNDIAL-S20-8-de-octubre-.pdf'
p=OUT/'pages/fcf-u20-media-original.pdf'
if not p.exists():p.write_bytes(read(u))
import fitz
doc=fitz.open(p)
for i,page in enumerate(doc):
 if 'alexei rojas' not in page.get_text().lower():continue
 print('PAGE',i+1,page.get_text()[:1200],page.get_images(full=True),flush=True)
 page.get_pixmap(matrix=fitz.Matrix(1,1)).save(OUT/('fcf-rojas-page-'+str(i+1)+'.png'))
 for im in page.get_images(full=True):
  x=doc.extract_image(im[0]);(OUT/'originals'/('fcf-page'+str(i+1)+'-xref'+str(im[0])+'.'+x['ext'])).write_bytes(x['image'])
