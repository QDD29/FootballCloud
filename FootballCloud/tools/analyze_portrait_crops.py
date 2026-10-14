"""Generate conservative DOM crop metadata without changing portrait PNGs.

Run from anywhere: python tools/analyze_portrait_crops.py
Optional reviewed override JSON: --overrides audit/.../crop-overrides.json
The saved crop-overrides.json in the round2 audit directory is used by default.
Overrides map a filename to {"rect": [x, y, width, height], "reason": "..."},
or null to explicitly keep the full image. Coordinates are original pixels.
Only reviewed alpha silhouettes with a head / neck / shoulder transition qualify.
Opaque images and ambiguous silhouettes remain untouched in the UI.
"""
import argparse
import hashlib
import json
import statistics
import sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
WEB = ROOT / 'football-portal/src/main/webapp'
AUDIT = ROOT / 'audit/media/20261008-portraits-round2'


def analyze(path):
    with Image.open(path) as source:
        image = source.convert('RGBA')
    width, height = image.size
    alpha = image.getchannel('A')
    result = {'file': path.name, 'size': [width, height],
              'sha256': hashlib.sha256(path.read_bytes()).hexdigest()}
    if alpha.getextrema()[0] >= 128:
        return result | {'status': 'unchanged', 'reason': 'opaque image; no reliable head silhouette'}
    pixels = alpha.load()
    rows = []
    for y in range(height):
        occupied = [x for x in range(width) if pixels[x, y] >= 128]
        rows.append((occupied[0], occupied[-1] + 1) if occupied else None)
    visible = [y for y, row in enumerate(rows) if row]
    if not visible:
        return result | {'status': 'unchanged', 'reason': 'empty alpha silhouette'}
    top, bottom = visible[0], visible[-1] + 1
    span = bottom - top
    radius = max(1, round(span * .008))
    widths = [statistics.median([(rows[j][1] - rows[j][0]) if rows[j] else 0
                                 for j in range(max(top, y-radius), min(bottom, y+radius+1))])
              if top <= y < bottom else 0 for y in range(height)]
    head_start, head_end = top + round(span*.08), top + round(span*.36)
    head_width = max(widths[head_start:head_end], default=0)
    neck_start, neck_end = top + round(span*.36), top + round(span*.62)
    neck_y = min(range(neck_start, neck_end), key=lambda y: widths[y])
    neck_width = widths[neck_y]
    torso_width = statistics.median(widths[top+round(span*.78):bottom])
    if head_width < width*.16 or neck_width < head_width*.40 or neck_width > head_width*.94 or torso_width < head_width*1.75:
        return result | {'status': 'unchanged', 'reason': 'ambiguous head / neck / shoulders',
                         'headWidth': head_width, 'neckWidth': neck_width, 'neckY': neck_y}
    shoulder_y = next((y for y in range(neck_y + 1, top+round(span*.76))
                      if widths[y] >= head_width*1.45), None)
    if shoulder_y is None or shoulder_y - neck_y < span*.04:
        return result | {'status': 'unchanged', 'reason': 'no stable shoulder transition'}
    # A little space above every visible hair pixel, then neck and the beginning
    # of the shoulders. Widen the square if necessary to retain all head pixels.
    crop_top = max(0, top-round(span*.018))
    crop_bottom = min(height, shoulder_y + round(span*.025))
    head_rows = [row for row in rows[top:neck_y+1] if row]
    head_left, head_right = min(row[0] for row in head_rows), max(row[1] for row in head_rows)
    center = statistics.median([(row[0]+row[1])/2 for row in head_rows])
    crop_size = max(crop_bottom-crop_top, round((head_right-head_left)*1.12))
    crop_left = max(0, min(width-crop_size, round(center-crop_size/2)))
    if crop_size > width or crop_left > head_left or crop_left+crop_size < head_right or crop_bottom <= neck_y:
        return result | {'status': 'unchanged', 'reason': 'cannot preserve complete hair / head safely'}
    return result | {'status': 'cropped', 'reason': 'alpha head / neck / shoulder transition',
                     'rect': [crop_left, crop_top, crop_size, crop_bottom-crop_top],
                     'headWidth': head_width, 'neckWidth': neck_width, 'neckY': neck_y,
                     'shoulderY': shoulder_y}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--overrides', type=Path)
    args = parser.parse_args()
    overrides_path = args.overrides
    if overrides_path is None and (AUDIT / 'crop-overrides.json').exists():
        overrides_path = AUDIT / 'crop-overrides.json'
    overrides = json.loads(overrides_path.read_text(encoding='utf-8-sig')) if overrides_path else {}
    results, metadata = [], {}
    for path in sorted((WEB / 'assets/media/real-heads').glob('p*.png')):
        result = analyze(path)
        if path.name in overrides:
            override = overrides[path.name]
            if override and override.get('sha256') and override['sha256'] != result['sha256']:
                raise ValueError('Reviewed source has changed; inspect again before cropping: ' + path.name)
            if override is None:
                result.update(status='unchanged', reason='reviewed override: retain original')
                result.pop('rect', None)
            else:
                rect = override['rect']
                width, height = result['size']
                if len(rect) != 4 or any(not isinstance(n, (int, float)) for n in rect) or rect[0] < 0 or rect[1] < 0 or rect[2] <= 0 or rect[3] <= 0 or rect[0]+rect[2] > width or rect[1]+rect[3] > height:
                    raise ValueError('Invalid reviewed crop: ' + path.name)
                result.update(status='cropped', rect=rect, reason='reviewed override: ' + override['reason'])
        results.append(result)
        if result['status'] == 'cropped':
            metadata['assets/media/real-heads/' + path.name] = {'size': result['size'], 'rect': result['rect']}
    AUDIT.mkdir(parents=True, exist_ok=True)
    (AUDIT / 'crop-analysis.json').write_text(json.dumps(results, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
    (WEB / 'assets/portrait-crops.js').write_text(
        '/* Generated by tools/analyze_portrait_crops.py. Source PNGs remain unchanged. */\n'
        'window.fcPortraitCrops = Object.freeze(' + json.dumps(metadata, indent=2) + ');\n', encoding='utf-8')
    summary = {'images': len(results), 'cropped': len(metadata), 'unchanged': len(results)-len(metadata),
               'unchangedFiles': [r['file'] for r in results if r['status'] == 'unchanged'],
               'overrides': str(overrides_path) if overrides_path else None}
    (AUDIT / 'crop-summary.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
    print(json.dumps(summary, ensure_ascii=False))


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    main()
