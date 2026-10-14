import hashlib
import json
from pathlib import Path
import sys
import portraits_b_20261009 as b

root = b.OUT
records = b.rows()
if sys.argv[1] == 'zyan':
    p = next(x for x in records if x['source_id'] == '591894')
    q = json.loads((root / '591894-new-d11a8b4d56.json').read_text(encoding='utf-8'))
    proof = root.parent / 'root-sources' / 'zyan-dom.json'
    dom = json.loads(proof.read_text(encoding='utf-8'))
    assert dom['url'] == q['profile_url']
    assert any(x.get('src') == q['image_url'] and x.get('alt') == 'Zyan Blake Profile Image' for x in dom['images'])
    for key in ['profile_url', 'image_url', 'local_original_path', 'format', 'size', 'sha256']:
        p[key] = q[key]
    p['identity_evidence'] = [
        {'source': 'Original imported Premier League source row', 'stable_source_id': p['source_id'], 'name': p['name'], 'teams': p['source_team_names'], 'row': p['source_links']},
        {'source': 'Official Nottingham Forest profile, live DOM observed by parent', 'url': dom['url'], 'local_evidence_path': str(proof), 'evidence_sha256': hashlib.sha256(proof.read_bytes()).hexdigest(), 'details': 'Profile names ZYAN Blake, age 18, B-team; actual img alt Zyan Blake Profile Image and exact public image UUID 6c1d5df0-a850-11f1-8735-f5659f329ad4. Same named player and source club; no cross-source numeric-ID inference.'}
    ]
    p['license'] = None
    p['attribution'] = 'Nottingham Forest FC official Zyan Blake profile and photograph; copyright retained, no open license asserted. Source and exact image URL retained.'
    p['public_identity'] = {'full_name': 'Zyan Blake', 'club': 'Nottingham Forest B team', 'age_observed': 18, 'observation_date': '2026-10-09', 'birth_date': None, 'nationality': None, 'notes': 'Birthday and nationality not established by this official page; no guessing from age.'}
    p['visual_review'] = {'date': '2026-10-09', 'method': 'B individually opened original via tools.view_image', 'finding': 'Single smiling player in red Forest shirt on grey background; whole black curly hair with top margin about 24px, clear face and complete neck. 600x600 native image, no logo/silhouette/person substitution.'}
    p['identity_status'] = 'confirmed_name_club_photo_binding'
    p['status'] = 'visually_verified_candidate'
    p['next_path'] = 'Parent crop integration and independent cross-review'
    p['search_log'].append({'action': 'Parent read actual official profile DOM; B independently read saved DOM and verified exact image binding, then downloaded and viewed original', 'url': q['profile_url'], 'image_url': q['image_url'], 'evidence_path': str(proof)})
    b.save(records)
    print('Zyan official photo adopted; B now 68 named photo candidates.')
elif sys.argv[1] == 'malcom-adopt':
    p = next(x for x in records if x['source_id'] == '678552')
    q = next(x for x in p['alternate_candidates'] if x.get('sha256', '').startswith('250e3c370a'))
    proof = root.parent / 'root-sources' / 'malcom-training-dom.json'
    dom = json.loads(proof.read_text(encoding='utf-8'))
    assert dom['url'] == q['profile_url']
    assert 'Malcom Dacosta Gonzalez has been invited to train alongside the senior Ecuador national team' in dom['text']
    assert any('HEWD3qZXYAAaTE4' in x.get('src', '') for x in dom['images'])
    old = {k: p.get(k) for k in ['profile_url', 'image_url', 'local_original_path', 'format', 'size', 'sha256', 'identity_evidence', 'attribution', 'license', 'visual_review']}
    if p.get('sha256') != q['sha256']:
        p.setdefault('superseded_candidates', []).append(old)
    old_evidence = p['identity_evidence']
    for key in ['profile_url', 'image_url', 'local_original_path', 'format', 'size', 'sha256']:
        p[key] = q[key]
    p['identity_evidence'] = old_evidence + [{'source': 'Official AFC Bournemouth Academy named training post, actual parent live DOM independently read by B', 'url': dom['url'], 'local_evidence_path': str(proof), 'evidence_sha256': hashlib.sha256(proof.read_bytes()).hexdigest(), 'published_date': '2026-03-26', 'details': 'Official account @afcb_academy explicitly names Malcom Dacosta Gonzalez invited to Ecuador senior national team training. Exact published image asset HEWD3qZXYAAaTE4 appears in the same post. Observed public webp-format and downloaded jpg share exact stable photo asset key. Imported PL678552 Bournemouth/Malcom and independent full name/DOB2008-04-17 evidence retained; no identity inference from cross-source numeric IDs.'}]
    p['license'] = None
    p['attribution'] = 'AFC Bournemouth Academy (@afcb_academy), 26 March 2026, Ecuador senior training photograph; original publisher copyright retained, no open redistribution license asserted. Exact official post and raw asset URL preserved.'
    p['visual_review'] = q['visual_review']
    p['identity_status'] = 'confirmed_name_club_photo_binding'
    p['status'] = 'visually_verified_candidate'
    p['next_path'] = 'Parent final head-neck crop and independent cross-review'
    q['status'] = 'adopted_visually_verified'
    q['identity_evidence'].append(p['identity_evidence'][-1])
    p['search_log'].append({'action': 'Official named post binding completed using actual parent DOM; B independently read text and exact image key, then adopted already individually viewed clear original', 'url': dom['url'], 'image_url': q['image_url'], 'evidence_path': str(proof)})
    b.save(records)
    print('Malcom clearer full-head original adopted; no AI required.')
elif sys.argv[1] == 'malcom-hold':
    p = next(x for x in records if x['source_id'] == '678552')
    q = json.loads((root / 'malcom-new-250e3c370a.json').read_text(encoding='utf-8'))
    q['status'] = 'held_official_post_binding'
    q['identity_evidence'] = [{'source': 'Actual web image_query result', 'url': q['profile_url'], 'details': 'Search query Malcom Dacosta Gonzalez Ecuador 2026 returned AFC Bournemouth Academy official post2037179760527188000 and exact HEWD3qZXYAAaTE4.jpg asset, described as Malcom Dacosta Gonzalez training with Ecuador senior team. Direct web.open returned403, so direct post reading not claimed; wait for official post/independent named caption confirmation.'}]
    q['visual_review'] = {'date': '2026-10-09', 'method': 'B original individually opened with tools.view_image', 'finding': '1200x1200 single foreground player in red/navy Ecuador training shirt, complete cornrow braids and neck, half-side face about180x210px and broad top margin; no crop clipping. Face quality clearly better than older55x80px action photo. Background people excluded.'}
    if not any(x.get('sha256') == q['sha256'] for x in p.get('alternate_candidates', [])):
        p.setdefault('alternate_candidates', []).append(q)
    p['search_log'].append({'action': 'Actual public web image search discovered official Academy Ecuador senior training post and downloadable named candidate; direct post page403, image exactURL downloaded and manually viewed', 'url': q['profile_url'], 'image_url': q['image_url'], 'status': q['status']})
    b.save(records)
    print('Malcom better original preserved pending official binding; old reference not replaced yet.')
