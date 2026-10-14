from pathlib import Path
import json,re,difflib
out=Path(__file__).resolve().parent
manifest=json.loads((out/'manifest.json').read_text(encoding='utf-8'))
pdfs=[x for x in manifest if x['file'].endswith('.pdf')]
ppt=next(x for x in manifest if x['file'].endswith('.pptx'))
slides=json.loads((out/(Path(ppt['file']).stem+'.json')).read_text(encoding='utf-8'))
visible=[x['slide'] for x in slides if 'slide' in x and not x['hidden']]
normal=lambda s: re.sub(r'\s+','',s).lower()
for index in range(1,6):
    if index<=3:
        data=json.loads((out/(Path(pdfs[index-1]['file']).stem+'.json')).read_text(encoding='utf-8'))
        native={x['page']:x['text'] for x in data}
    elif index==4:
        native={i+1:next(x['text'] for x in slides if x.get('slide')==num) for i,num in enumerate(visible)}
    else:
        native={}
    seen=set(); parts=[]
    for p in sorted((out/f'render-{index}').glob('*.ocr.txt')):
        page=int(p.name.split('-')[1].split('.')[0])
        text=p.read_text(encoding='utf-8')
        existing=normal(native.get(page,''))
        additions=[]
        for line in text.splitlines():
            key=normal(line)
            if len(key)<3 or key in seen or key in existing:continue
            # Native text was already read in full; suppress near-identical OCR duplicates.
            match=difflib.SequenceMatcher(None,key,existing,autojunk=False).find_longest_match()
            if existing and match.size/len(key)>0.64:continue
            seen.add(key);additions.append(re.sub(r'(?<=[\u4e00-\u9fff])\s+(?=[\u4e00-\u9fff])','',line))
        label=f'page {page}' if index!=4 else f'slide {visible[page-1]} (render page {page})'
        parts.append('=== '+label+' ===\n'+'\n'.join(additions))
    dest=out/f'ocr-supplement-{index}.txt'
    dest.write_text('\n\n'.join(parts),encoding='utf-8')
    print(index,len(parts),sum(map(len,parts)))
print('PPT hidden:',[x['slide'] for x in slides if x.get('hidden')])
print('PPT XML order changes:',[(x['slide'],x['part']) for x in slides if 'slide'in x and x['part']!=f'ppt/slides/slide{x["slide"]}.xml'])
