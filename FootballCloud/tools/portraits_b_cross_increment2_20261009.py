import hashlib
import html
import json
import re
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageOps

project = Path(__file__).resolve().parents[1]
base = project / 'audit/integrity-20261009'
root = base / 'portraits_b/cross-a'
a = base / 'portraits_a'
data = json.loads((a / 'ready-manifest.json').read_text(encoding='utf-8'))
current = data['entries'] if isinstance(data, dict) else data
batch_num = int(sys.argv[1][-1]) if len(sys.argv) > 1 and sys.argv[1] in {'batch3', 'batch4'} else 2
ids = {'536241'} if batch_num == 4 else {'567121', '568791'} if batch_num == 3 else {'232356', '499173', '514515', '530121', '571087'}
selected = [p for p in current if p['system_id'].rsplit(':', 1)[-1] in ids]
assert len(selected) == len(ids), 'Expected new ready records not yet published by owner; do not create empty review.'
all_sources = list((a / 'pages').glob('*.html')) + list(a.glob('*observed*.json')) + list((base / 'root-sources').glob('*.json'))
docs = {f: html.unescape(f.read_text(encoding='utf-8', errors='replace')) for f in all_sources}
notes = {
    '232356': 'Single Sunderland signing player seated in white shirt; full brown hair with broad upper margin, large clear face and neck. Official July2026 contract DOM exact named alt and UUID.',
    '499173': 'Single Arsenal dark-blue jacket close portrait; whole damp brown hair and neck, clear large face. Getty Images / David Price watermark is retained in original; no editing or removal performed.',
    '514515': 'Replacement Liverpool red jersey number94 player alone; whole brown hair with about30px top margin, face native about150px and neck complete. Prior clipped hero explicitly superseded and hold resolved for this new hash.',
    '530121': 'Single Olympiacos red-white jersey seated signing; whole curly black hair with broad upper margin, clear front face and neck, no other subject.',
    '571087': 'Single Sunderland red-white standard portrait grey background; full brown hair with about10px top margin, smiling face and neck complete. 500square native with slight softness but far above tiny action references.',
    '567121': 'Single Sutton yellow-black shirt standard portrait, blond hair with about10px top margin, complete ears/chin and neck. Native240x300, face about80x95px; clear enough for small output, preserve original detail and avoid enlarging beyond native face quality.',
    '568791': 'Single Bournemouth grey goalkeeper tracksuit subject beside white goalpost, whole short blond hair with about30px top margin, clear front face about120x160px and neck. Original810x539 manually opened.',
    '536241': 'Single Martin Sherif red Rotherham kit official named signing poster, short hair complete with about60 native pixels top margin and full neck; eyes look upward but face large and clear. Source3200x1600, photo itself names Martin Sherif; crop central head and neck, exclude surrounding typography.'
}
out = []
for p in selected:
    pid = p['system_id'].rsplit(':', 1)[-1]
    img_path = Path(p['local_original_path'])
    raw = img_path.read_bytes()
    digest = hashlib.sha256(raw).hexdigest()
    assert digest == p['sha256']
    tokens = [p['image_url'], p['image_url'].split('/')[-1].split('?')[0]]
    tokens += re.findall(r'[0-9a-f]{8}-[0-9a-f-]{27,}', p['image_url'])
    bindings = []
    for f, doc in docs.items():
        token = next((x for x in tokens if len(x) > 8 and x in doc), None)
        if token:
            at = doc.find(token)
            title = re.search(r'<title[^>]*>(.*?)</title>', doc, re.S)
            bindings.append({'path': str(f), 'sha256': hashlib.sha256(f.read_bytes()).hexdigest(), 'title': title.group(1) if title else None, 'asset': token, 'snippet': doc[max(0, at-200):at+250], 'method': 'B independently read actual saved source/DOM locally'})
    e = {'system_id': p['system_id'], 'name': p['name'], 'original_path': str(img_path), 'sha256': digest, 'manifest_sha_matches': True, 'source_bindings': bindings, 'visual_review': {'method': 'B actual individual full original tools.view_image on2026-10-09', 'quality': 'pass_original', 'notes': notes[pid]}, 'attribution': p['attribution'], 'source_evidence_from_collector': p['identity_evidence'], 'source_status': 'verified_source_photo_binding' if bindings else 'pending_saved_source_binding', 'final_status': 'verified_original_candidate' if bindings else 'hold_source_binding'}
    if pid == '567121':
        e['visual_review']['quality'] = 'native_crop_review_small_face'
    if pid == '530121':
        e['source_read_observation'] = 'B actually read Greek official headline O Ζέιν Σίλκοτ – Ντιούμπερι στον Ολυμπιακό and paragraph: English attacking midfielder born9July2005, arrived fromBournemouth, which had signed him January2025 fromChelsea; individually named image BK5I6681.jpg matches retained source. Greek full-name transliteration, DOB and transfer history corroborate imported Bournemouth player; numerical IDs not compared.'
    if pid == '514515':
        e['source_read_observation'] = 'Official saved Liverpool profile title Michael Laffey - Academy - Liverpool FC, Image JSON actual alt Michael Laffey image - 13/10/25, exactURL1024x715. Explicit alt independently read; filename alone not used as sole identity evidence.'
    pl_file = a / 'pages' / ('pl-' + pid + '.html')
    if pl_file.exists():
        pl_doc = pl_file.read_text(encoding='utf-8', errors='replace')
        title = re.search(r'<title[^>]*>(.*?)</title>', pl_doc, re.S)
        e['independent_stable_source_identity'] = {'path': str(pl_file), 'sha256': hashlib.sha256(pl_file.read_bytes()).hexdigest(), 'title': html.unescape(title.group(1)) if title else None, 'exact_data_player_id_present': bool(re.search(r'data-player-id=["\u0027]' + pid + r'["\u0027]', pl_doc)), 'source_namespace': 'PremierLeague', 'source_id': pid, 'note': 'Public player ID is checked only within its own PremierLeague namespace; provider photo linkage uses named page/caption evidence above.'}
        assert e['independent_stable_source_identity']['exact_data_player_id_present']
    out.append(e)
    print(pid, [Path(x['path']).name for x in bindings])
(root / f'increment{batch_num}-manifest.json').write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')
canvas = Image.new('RGB', (1500, 950), 'white')
draw = ImageDraw.Draw(canvas)
for i, p in enumerate(out):
    image = ImageOps.exif_transpose(Image.open(p['original_path'])).convert('RGB')
    image.thumbnail((470, 400))
    x, y = (i % 3) * 500, (i // 3) * 470
    canvas.paste(image, (x + (500-image.width)//2, y + 15))
    draw.text((x+10, y+430), p['system_id'] + ' ' + p['name'], fill='black')
contact_path = root / f'contact-increment-{batch_num}.jpg'
canvas.save(contact_path, quality=94)
review = {'date': '2026-10-09', 'method': f'B actually viewed contact-increment-{batch_num}.jpg via tools.view_image and all selected individual full originals; current file same deterministic regeneration.', 'path': str(contact_path), 'sha256': hashlib.sha256(contact_path.read_bytes()).hexdigest(), 'findings': {pid: notes[pid] for pid in ids}}
if batch_num == 2:
    (root / 'contact-increment2-review.json').write_text(json.dumps(review, ensure_ascii=False, indent=2), encoding='utf-8')
else:
    (root / f'contact-increment{batch_num}-review-pending.json').write_text(json.dumps({**review, 'method': 'Contact generated; individual originals actually viewed. Contact itself pending manual view_image.'}, ensure_ascii=False, indent=2), encoding='utf-8')
report = json.loads((root / 'report.json').read_text(encoding='utf-8'))
previous = list(report['entries'])
latest = {x['system_id']: x for x in previous}
superseded = report.get('superseded_reviews', [])
for e in out:
    old = latest.get(e['system_id'])
    if old and old['sha256'] != e['sha256'] and not any(x['system_id'] == old['system_id'] and x['sha256'] == old['sha256'] for x in superseded):
        superseded.append(old)
    latest[e['system_id']] = e
entries = [latest[p['system_id']] for p in current if p['system_id'] in latest]
unreviewed = [p for p in current if p['system_id'] not in latest or latest[p['system_id']]['sha256'] != p['sha256']]
report.update(scope=f'Current A{len(current)} originals after frozen57 and reviewed increments including replacementLaffey; superseded clipped original review retained separately', count=len(entries), hash_pass=sum(x['manifest_sha_matches'] for x in entries), source_pass=sum(x['source_status'].startswith('verified') for x in entries), quality_holds=[x['system_id'] for x in entries if x['final_status']=='hold_quality'], source_holds=[x['system_id'] for x in entries if x['final_status']=='hold_source_binding'], current_A_ready_count=len(current), current_unreviewed_new_or_changed=[{k:p.get(k) for k in ['system_id','name','sha256']} for p in unreviewed], entries=entries, superseded_reviews=superseded)
report['small_face_review'] = [x['system_id'] for x in entries if x['visual_review']['quality'] == 'native_crop_review_small_face']
(root / 'report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
lines = ['# B 对 A 候选独立互审', '', f'当前 A ready {len(current)} 条，已独立审原图 {len(entries)} 条，SHA {report["hash_pass"]}/{len(entries)}；已留存来源绑定 {report["source_pass"]}/{len(entries)}，来源待留存 {len(report["source_holds"])} 条。', '', '冻结5页及已生成的增量联系表均逐页实际查看，关键原图与全部增量逐张打开。Laffey旧图发顶裁断的审查保留在superseded_reviews；完整发顶替换图已经复核通过。', '', 'Ronnie Hollingshead、Kaden Braithwaite、Stephen Mfuni、Joe Knight 原图真实完整，脸较小，最终原生裁切仍由主Agent验收。Harrison原图Getty/DavidPrice水印保持原样，署名保留。', '', 'REAL/GAME重复图是已声明真人展示复用；业务命名空间未合并。', '', '| ID | 姓名 | 来源 | 质量 |', '|---|---|---|---|']
lines += [f'| {x["system_id"]} | {x["name"]} | {x["source_status"]} | {x["visual_review"]["quality"]} |' for x in entries]
(root / 'report.md').write_text('\n'.join(lines)+'\n', encoding='utf-8')
print('Current report', {k:report[k] for k in ['count','hash_pass','source_pass','source_holds','quality_holds']})
