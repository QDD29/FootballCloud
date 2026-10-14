import sys
import json
import re
import html
import hashlib
import io
from pathlib import Path
import requests
from PIL import Image

root = Path(r'D:\云服务工程项目\FootballCloud\audit\integrity-20261009\portraits_b')
sources = {
    'malcom-universo-2026': 'https://www.eluniverso.com/deportes/futbol/quien-es-malcom-dacosta-la-joya-del-bournemouth-que-sorprendio-en-la-convocatoria-de-ecuador-nota/?outputType=amp',
    'malcom-comercio-2026': 'https://www.elcomercio.com/deportes/futbol/malcom-dacosta-primer-gol-bournemouth-premier-league/',
    'malcom-diario-2026': 'https://www.eldiario.ec/deportes/malcom-dacosta-el-ecuatoriano-que-sigue-ganando-espacio-en-el-bournemouth-de-marco-rose-16072026/'
}
if sys.argv[1] == 'pages':
    for key, url in sources.items():
        try:
            response = requests.get(url, timeout=25)
            response.raise_for_status()
            data = response.content
            (root / (key + '.html')).write_bytes(data)
            doc = html.unescape(data.decode('utf-8', errors='replace'))
            urls = list(dict.fromkeys(re.findall(r'https?://[^\s<>"\u0027]+', doc)))
            candidates = [u for u in urls if any(t in u.lower() for t in ['dacosta', 'malcom', 'futbolecuador', 'cloudfront', 'upload/2026', 'wp-content/uploads', 'instagram.com/p/'])]
            print(key, candidates[:20], flush=True)
        except Exception as exc:
            print(key, str(exc), flush=True)
elif sys.argv[1] == 'image':
    url = sys.argv[2]
    source_id = sys.argv[4] if len(sys.argv) > 4 else '678552'
    try:
        response = requests.get(url, timeout=30)
        response.raise_for_status()
        data = response.content
        img = Image.open(io.BytesIO(data))
        img.load()
        digest = hashlib.sha256(data).hexdigest()
        suffix = '.png' if img.format == 'PNG' else '.webp' if img.format == 'WEBP' else '.jpg'
        path = root / 'originals' / ('p' + source_id + '-' + digest[:10] + suffix)
        path.write_bytes(data)
        result = {'source_id': source_id, 'profile_url': sys.argv[3], 'image_url': url, 'local_original_path': str(path), 'sha256': digest, 'size': list(img.size), 'format': img.format, 'status': 'pending_visual_review'}
        (root / (source_id + '-new-' + digest[:10] + '.json')).write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
        print(result, flush=True)
    except Exception as exc:
        print(url, str(exc), flush=True)
