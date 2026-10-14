import json,csv,zipfile,posixpath,re
from pathlib import Path
from xml.etree import ElementTree as E
out=Path(__file__).parent
source=out.parent.parent/'source'
inventory=json.loads((out/'pptx-object-inventory.json').read_text(encoding='utf-8'))
ns={'a':'http://schemas.openxmlformats.org/drawingml/2006/main'}
with zipfile.ZipFile(inventory['source']) as z:
 diagrams=[]
 for part in inventory['diagram_parts']:
  if not part.endswith('.xml'):continue
  root=E.fromstring(z.read(part))
  texts=[e.text or '' for e in root.findall('.//a:t',ns)]
  diagrams.append({'part':part,'root_tag':root.tag,'texts':texts})
 linked=[]
 for s in inventory['slides']:
  rr=[r for r in s['relationships'] if '/diagram' in r['Type']]
  if rr:linked.append({'slide':s['sequence'],'part':s['part'],'relationships':rr})
 (out/'smartart-data.json').write_text(json.dumps({'diagrams':diagrams,'linked_slides':linked},ensure_ascii=False,indent=2),encoding='utf-8')
 (out/'smartart-data.txt').write_text('\n\n'.join(d['part']+'\n'+'\n'.join(d['texts']) for d in diagrams)+'\n\nSLIDE LINKS\n'+json.dumps(linked,ensure_ascii=False,indent=2),encoding='utf-8')
print((out/'smartart-data.txt').read_text(encoding='utf-8'))
focused={'S1':[9,11,13,14,19,30,32,35,42,43,69,70,89,116],'S2':[1,2,3,4],'S3':[21,22,65,69],'S4':[41,45,47,48,80],'S5':[87]}
rows=[]
requirements=json.loads((out/'requirement-candidates.json').read_text(encoding='utf-8'))
def expand(spec):
 nums=set()
 for a,b in re.findall(r'(\d+)(?:[–—-](\d+))?',spec):
  nums.update(range(int(a),int(b or a)+1))
 return nums
links={}
for r in requirements:
 loc=r['locator']
 primary=re.split(r'[；;]',loc)[0]
 spec=primary.split('（')[0]
 primary_nums=set()
 for part in re.findall(r'[ps]([\d/–—-]+)',spec):primary_nums.update(expand(part if r['source_id']!='S2' else part.split('/')[0]))
 for p in primary_nums:links.setdefault((r['source_id'],p),[]).append(r)
 for src,spec in re.findall(r'(S[1-5])\s*[ps]([\d/–—-]+)',loc):
  for p in expand(spec):
   if r not in links.setdefault((src,p),[]):links[(src,p)].append(r)
for src,count in [('S1',117),('S2',4),('S3',72),('S4',84),('S5',91)]:
 for p in range(1,count+1):
  img=source/src/(f'page-{p}.png' if src=='S2' else f'page-{p:03}.png' if src in ('S1','S4') else f'page-{p:02}.png')
  hidden=src=='S4' and p in [14,37,40,81]
  rr=links.get((src,p),[])
  rows.append({'source_id':src,'original_page_or_slide':p,'full_text_read':True,'notes_read':src=='S4','hidden_slide':hidden,'visual_review':'single-page full-resolution inspected' if p in focused[src] else '4-page contact image actually viewed','image_evidence':str(img),'linked_requirement_ids':' | '.join(x['requirement_id'] for x in rr),'linked_attributes':' | '.join(dict.fromkeys(x['attribute'] for x in rr)),'page_review_note':'按精确引用关联到独立候选；原文摘录/解释/验收见候选清单' if rr else '全文及图已读；该页无独立提炼的新增硬要求（理论展开、示例、标题或操作连续页），不得据此制造缺失项','questions':' | '.join(dict.fromkeys(x['ambiguity'] for x in rr if x['ambiguity'])),'ocr_read_limit':'全量OCR已生成，但A未逐文件全部阅读全文；不能声明OCR全部亲读','fine_text_limit':'未放大页内细小截屏文字不保证全部辨清' if p not in focused[src] else '已看单页；原图本身小字/截图仍可能有限','source_derivative_limit':'DOC当前原文COM完整读取；图为同SHA原件2026-09-28派生PDF经文字对照后本轮重新渲染，并非本轮Word导出成功' if src=='S2' else ''})
(out/'reading-coverage.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
with (out/'reading-coverage.csv').open('w',newline='',encoding='utf-8-sig') as f:
 w=csv.DictWriter(f,fieldnames=rows[0].keys());w.writeheader();w.writerows(rows)
assert len(rows)==368
assert all(Path(x['image_evidence']).exists() for x in rows)
print('Coverage rows:',len(rows))
