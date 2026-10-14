"""Record the completed manual review of B's 10 assigned release teams."""
import hashlib
import json
from pathlib import Path
from PIL import Image

project = Path(__file__).resolve().parents[1]
audit = project / 'audit/integrity-20261009'
source = audit / 'verification-final-release/teams'
dest = audit / 'portraits_b/final-team-review.json'
team_ids = sorted(int(p.name.split('-')[0]) for p in source.glob('*-roster.json'))
assigned = team_ids[10:20]
expected = [21, 31, 36, 39, 43, 54, 56, 90, 91, 94]
assert assigned == expected and len(team_ids) == 20

# These exact pages were actually opened through tools.view_image before recording.
viewed = ['21-1.jpg', '21-2.jpg', '31-1.jpg', '31-2.jpg', '36-1.jpg', '36-2.jpg', '39-1.jpg', '39-2.jpg', '43-1.jpg', '43-2.jpg', '54-1.jpg', '54-2.jpg', '56-1.jpg', '56-2.jpg', '56-3.jpg', '90-1.jpg', '90-2.jpg', '91-1.jpg', '91-2.jpg', '94-1.jpg', '94-2.jpg']
observations = {
    21: ('West Ham', 'Airidas whole blond hair/neck intact in replacement action portrait; Joshua Ajala full braided hair and neck. All visible portraits correspond to single subjects; no obvious identity or cropping anomaly.'),
    31: ('Crystal Palace', 'Asher yellow-kit action portrait includes entire braided bun; Franco blue/red action crop retains full hair and clear profile; Ben Casey/Rio Cardines/Joel Drakes-Thomas and other standard portraits contain full heads and necks. No obvious identity or cropping anomaly.'),
    36: ('Brighton', 'Charlie Tasker action portrait, Freddie Simmonds long-hair portrait, Joe Knight Sutton loan portrait, Oriola and Nils Ramming interview crops retain whole heads/necks. Joe native face is smaller; acceptable for small display, avoid enlarging beyond available detail. No obvious wrong person or silhouette.'),
    39: ('Wolves', 'Alfie Brooks and Alfie Pond are declared AI-assisted outputs, separately documented, and visibly preserve complete head/neck. Other portraits include complete hair and neck: Bastien locks, Ethan, Jerome, Josh Gracey, Leon Chiwome, Luke Rawlings, Saheed Olagunju and Tom Edozie. Saheed side portrait is darker but facial profile remains visible. No obvious wrong person or clipping.'),
    43: ('Man City', 'Floyd Samba correct central signing subject, Charlie Gray single Academy subject, Kian Noble, Reigan Heskey, Tyrone Samba complete heads/necks. Kaden Braithwaite and Stephen Mfuni retain smaller native faces/action side views; full head and neck present, no identity mismatch apparent.'),
    54: ('Fulham', 'Alfie McNally and Samuel Amissah standard portraits retain complete hair outlines and necks; Seth Ridgeon close portrait retains whole blond hair. Full page2 has all remaining players; no placeholder, obvious wrong person or cropping anomaly.'),
    56: ('Sunderland', 'Finn Geragusyan replacement match portrait contains whole light-brown hair with adequate margin; Jaydon, Jenson and Harrison Jones display distinct correct collected portraits; Jenson contract portrait full hair/neck; Jack Whittaker whole head and neck. Third page6 players also viewed. No obvious identity or cropping anomaly.'),
    90: ('Burnley', 'Darko Churlinov central signing person correctly cropped, Ellis Clark full side head, George Brierley, Kian McMahon-Brown, Oliver Pimlott and Oluwasuen Adewumi whole heads/necks. Murray Scotland4 source complete head/neck but looking downward and native face remains softer than studio portraits; parent/C previously accepted this improved original. No obvious swapped person or clipping.'),
    91: ('Bournemouth', 'Callan McKenna full goalkeeper head/neck, Charlie Stevens correct foreground player, Daniel Adu-Adjei complete head/neck, Malcom clear Ecuador half-side training face with whole cornrows and neck, Zain complete signed-photo hair/neck. No obvious identity or cropping anomaly.'),
    94: ('Brentford', 'Conor McManus correct single subject with hand below/away from face; Luka Bentt, Ollie Shield and Riley Owen corresponding standard figures with full heads/necks. All remaining studio portraits visible; no obvious wrong person, silhouette or clipping.')
}
team_reports = []
for team_id in assigned:
    roster_path = source / f'{team_id}-roster.json'
    roster = json.loads(roster_path.read_text(encoding='utf-8'))
    pages = sorted(source.glob(f'{team_id}-*.jpg'), key=lambda p: int(p.stem.split('-')[1]))
    assert all(p.name in viewed for p in pages)
    page_records = []
    for page in pages:
        with Image.open(page) as img:
            size = list(img.size)
        page_records.append({'file': str(page), 'sha256': hashlib.sha256(page.read_bytes()).hexdigest(), 'size': size, 'actually_viewed': True, 'method': 'tools.view_image full contact page, B human-visible review', 'blocking_anomalies': []})
    team_reports.append({'numeric_sort_position': team_ids.index(team_id)+1, 'team_id': team_id, 'team_name': observations[team_id][0], 'roster_file': str(roster_path), 'roster_sha256': hashlib.sha256(roster_path.read_bytes()).hexdigest(), 'roster_records': len(roster), 'page_count': len(pages), 'pages': page_records, 'observations': observations[team_id][1], 'blocking_anomalies': [], 'visual_status': 'reviewed_no_blocking_anomaly'})
assert len(viewed) == sum(t['page_count'] for t in team_reports) == 21
declared_generated = []
for file in ['alfie-brooks-generation-evidence.json', 'alfie-pond-generation-evidence.json']:
    path = audit / 'imagegen' / file
    info = json.loads(path.read_text(encoding='utf-8'))
    declared_generated.append({'system_id': info['system_id'], 'evidence_file': str(path), 'evidence_sha256': hashlib.sha256(path.read_bytes()).hexdigest(), 'type': 'user_authorized_AI_assisted_portrait', 'note': 'Declared provenance retained by parent/C; final team review does not relabel this as an unmodified real photograph.'})
report = {'reviewer': 'portraits_b', 'date': '2026-10-09', 'input': 'verification-final-release', 'assignment': 'Numeric team-ID sort positions11-20, all pages', 'team_count': len(team_reports), 'page_count': len(viewed), 'roster_record_occurrences': sum(t['roster_records'] for t in team_reports), 'all_assigned_pages_actually_viewed': True, 'blocking_anomalies': [], 'visual_result': 'No obvious mismatched person, generic placeholder/silhouette, missing image, or clipped head/neck detected in assigned pages.', 'quality_notes': [{'system_id': 'REAL:PL:PLAYER:567121', 'page': '36-2.jpg', 'note': 'Joe Knight official240x300 standard photo; native face about80x95px, complete and clear for small output.'}, {'system_id': 'REAL:PL:PLAYER:554054', 'page': '43-1.jpg', 'note': 'Kaden Braithwaite action portrait has smaller native face; complete head/neck, keep native detail.'}, {'system_id': 'REAL:PL:PLAYER:566213', 'page': '43-2.jpg', 'note': 'Stephen Mfuni smaller side-view action face, complete head/neck.'}, {'system_id': 'REAL:PL:PLAYER:589117', 'page': '90-2.jpg', 'note': 'Murray Campbell downward-facing Scotland action photo has limited native detail but complete head/neck; matches independently verified accepted original.'}], 'declared_generated_portraits_in_scope': declared_generated, 'scope_limit': 'This is final visual composition/anomaly review. Source identity proofs are recorded separately in original/source cross-review reports. Seasonal observed association is not inferred from current jersey or changed by this review.', 'teams': team_reports}
dest.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
print({k: report[k] for k in ['team_count', 'page_count', 'roster_record_occurrences', 'all_assigned_pages_actually_viewed', 'blocking_anomalies']})
