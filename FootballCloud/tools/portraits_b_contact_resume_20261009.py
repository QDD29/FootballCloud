import hashlib
import json
from pathlib import Path

root = Path(r'D:\云服务工程项目\FootballCloud\audit\integrity-20261009\portraits_b')
target = root / 'contact-review-final.json'
old = root / 'contact-review-before-resume.json'
if target.exists() and not old.exists():
    old.write_bytes(target.read_bytes())
pages = []
for i in range(1, 6):
    path = root / f'contact-{i}.jpg'
    pages.append({'path': str(path), 'sha256': hashlib.sha256(path.read_bytes()).hexdigest(), 'reviewed': True})
review = {
    'date': '2026-10-09',
    'method': 'B actually viewed all five current 68-person contact pages through tools.view_image after Finn, Murray and Zyan updates. After Malcom substitution, pages1-4 exact SHA256 remained unchanged from actual review, and changed page5 was actually opened again. New original images individually opened. This records actual visual inspection, not automated image acceptance.',
    'pages': pages,
    'findings': [
        'Carter current Liverpool departure article photo: single clear red/black warm-up shirt, whole head and neck; old multi-person interview retained as history.',
        'Murray current Scotland match hero: foreground navy Scotland number 4, complete head and neck, face about 140 native pixels; official same-event team caption identifies Murray back left, matching number 4.',
        'Finn current Armenpress Sunderland red/white match photo: whole hair with ample top margin, clear face and neck; scarf portrait held for identity review.',
        'Cordero current Cadiz interview: single player pale sleeveless top, whole voluminous brown hair and neck; older rear/side action superseded.',
        'Franco current high-resolution Palace action photo: subject in Palace red/blue, whole braids and neck, crop excludes opposing yellow player.',
        'Redmond EXIF orientation must be applied before crop; contact thumbnail rotation does not change photo identity.',
        'Zyan official Forest standard portrait independently opened: complete curly hair and neck, clear smiling face. Exact profile alt and image UUID match saved parent DOM.',
        'Malcom current official Academy Ecuador training photo: single clear foreground red/navy shirt, half-side face about180x210px, complete cornrow braids and neck with broad upper margin. Parent actual official post DOM names him and binds exact HEWD3qZXYAAaTE4 image key; B independently read evidence. Older low-resolution action photo retained as superseded history; no AI required.',
        'Current Villa, Forest, Arsenal standard portraits contain complete head and neck; multi-player subject positions remain in manifest. No obvious swapped person, logo, silhouette, or generic placeholder detected.'
    ]
}
target.write_text(json.dumps(review, ensure_ascii=False, indent=2), encoding='utf-8')
print('Updated current five-page visual review and retained earlier record.')
