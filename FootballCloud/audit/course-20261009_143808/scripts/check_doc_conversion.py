from pathlib import Path
from pypdf import PdfReader
import json,re,difflib,hashlib
r=Path(__file__).resolve().parents[1];d=r/'source/S2';pdf=d/'verified-prior-conversion.pdf'
body=(d/'body.txt').read_text(encoding='utf-8');pages=PdfReader(pdf).pages;texts=[]
for i,p in enumerate(pages,1):
 t=p.extract_text();texts.append(t);(d/f'page-{i:03}.txt').write_text(t,encoding='utf-8')
def norm(s):return re.sub(r'[\s\x00-\x1f]+','',s)
a=norm(body);b=norm(''.join(texts));diff=[{'kind':op,'doc':a[i:j],'pdf':b[k:l]} for op,i,j,k,l in difflib.SequenceMatcher(None,a,b,autojunk=False).get_opcodes() if op!='equal']
proof={'original_doc_sha256':json.loads((r/'source/manifest.json').read_text(encoding='utf-8'))[1]['sha256'],'prior_manifest_doc_sha256':'a52bcbbee115f50f2f22572b33e90d689a458d9e5c64eff6f9022cac397c271e','conversion_pdf_sha256':hashlib.sha256(pdf.read_bytes()).hexdigest(),'pages':len(pages),'current_doc_read':'2026-10-09 readonly Word COM, full StoryRanges, 1 table, 0 inline shapes/text boxes','derivative_origin':'2026-09-28 Word conversion; current ExportAsFixedFormat hung and audit-only WINWORD processes stopped. Reused unchanged-source derivative after text comparison, newly rendered with Poppler. Not a current conversion success.','differences':diff}
(d/'conversion-verification.json').write_text(json.dumps(proof,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(proof,ensure_ascii=False,indent=2))
