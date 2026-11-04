"""Publish an explicitly reviewed identity manifest through existing authenticated APIs.

Default is a read-only plan. --apply is required. Test writes use the isolated
runtime guard; local publication is the user's actual data-maintenance action.
No raw publications, existing mappings or simulation saves are rewritten.
"""
import argparse
import hashlib
import json
import uuid
from pathlib import Path
from urllib.parse import urlencode
from http_client import Client, ROOT
from verify_training import guard
from review_player_identities import normalize


def test_receipt_valid(receipt, digest):
    return receipt.get('target') == 'test' and receipt.get('status') == 'VERIFIED_AND_ACTIVE' and receipt.get('manifestSha256') == digest


def linked_rows(read, fixed):
    rows, total, page = [], None, 1
    while total is None or len(rows) < total:
        result = read('/player-profiles?' + urlencode(dict(fixed, source='LINKED', pageSize=100, page=page)))
        if result.get('errors') or total is not None and result['total'] != total:
            raise ValueError('Linked directory changed or a source failed during verification')
        total = result['total']
        if not result['items'] and len(rows) < total:
            raise ValueError('Linked directory was truncated')
        rows.extend(result['items']); page += 1
        if len({row['id'] for row in rows}) != len(rows):
            raise ValueError('Duplicate player across linked result pages')
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', choices=['test', 'local'], required=True)
    parser.add_argument('--apply', action='store_true')
    parser.add_argument('--manifest', type=Path, default=ROOT / 'audit/player-identity-merge-20261102/verified-manifest.json')
    args = parser.parse_args()
    folder = ROOT / '.runtime/player-identity-review'
    manifest_path = args.manifest
    manifest = json.loads(manifest_path.read_text(encoding='utf-8'))
    reviewed = manifest['verified']
    if not reviewed or not manifest['notVerifiedByNameAlone']:
        raise ValueError('No independently reviewed identities')
    for row in reviewed:
        if row['rawFcBirthDate'] != row['officialBirthDate'] or not row['officialSources'] or not row['bodySha256']:
            raise ValueError('Incomplete evidence')
    if len({r['realPlayerId'] for r in reviewed}) != len(reviewed) or len({r['gamePlayerId'] for r in reviewed}) != len(reviewed):
        raise ValueError('Ambiguous identity manifest')
    if args.target == 'test':
        meta, _ = guard()
        base, password_file = meta['url'].rstrip('/') + '/api/v1', Path(meta['adminPasswordFile'])
    else:
        config = json.loads((ROOT / '.local/runtime.json').read_text(encoding='utf-8-sig'))
        base = 'http://127.0.0.1:' + str(config['tomcatHttpPort']) + '/football-portal/api/v1'
        password_file = ROOT / '.local/admin-password.txt'
        accepted = folder / 'publish-test.json'
        if args.apply and (not accepted.exists() or not test_receipt_valid(json.loads(accepted.read_text(encoding='utf-8')), hashlib.sha256(manifest_path.read_bytes()).hexdigest())):
            raise ValueError('Run acceptance of this exact manifest on the isolated environment first')
    client = Client()
    client.base = base

    def data(method, path, body=None):
        if args.target == 'test':
            guard()
        return client.call(method, path, body)['data']

    active = data('GET', '/releases/active')
    print(json.dumps({'target': args.target, 'reviewedPairs': len(reviewed), 'apply': args.apply}), flush=True)
    if not args.apply:
        return
    client.login('admin', password_file.read_text(encoding='utf-8-sig').strip())
    folder.mkdir(parents=True, exist_ok=True)
    report_file = folder / ('publish-' + args.target + '.json')
    report = {'manifestSha256': hashlib.sha256(manifest_path.read_bytes()).hexdigest(), 'target': args.target,
              'previousRelease': active, 'reviewedPairs': len(reviewed), 'status': 'PREPARING'}
    report_file.write_bytes((json.dumps(report, indent=2) + '\n').encode('utf-8'))
    old = data('GET', '/admin/game/identity-matches?' + urlencode({'mappingVersion': active['identityMappingVersion'], 'status': 'CONFIRMED'}))['items']
    if len(old) >= 100:
        raise ValueError('Existing mapping exceeds this publisher review limit')
    pairs = {(r['gamePlayerId'], r['realPlayerId']): r for r in reviewed}
    for row in old:
        pairs.setdefault((row['gamePlayerId'], row['realPlayerId']), row)
    if len({g for g, _ in pairs}) != len(pairs) or len({r for _, r in pairs}) != len(pairs):
        raise ValueError('New review conflicts with existing confirmed identities')
    version = 'VERIFIED_20261102_' + uuid.uuid4().hex[:12]
    report['mappingVersion'] = version
    for (game_id, real_id), row in pairs.items():
        evidence = ('Existing confirmed mapping retained: ' + str(row.get('evidence', ''))) if 'officialSources' not in row else (
            row['review'] + ' Birth: ' + row['rawFcBirthDate'] + '; ' + '; '.join(row['officialSources']))
        match = data('POST', '/admin/game/identity-matches', {'gamePlayerId': game_id, 'realPlayerId': real_id,
                    'mappingVersion': version, 'evidence': evidence[:1000]})
        result = data('POST', '/admin/game/identity-matches/' + str(match['id']) + '/confirm?' + urlencode({'catalogPublicationId': active['catalogPublicationId']}),
                    {'expectedVersion': match['version'], 'evidence': evidence[:1000]})
        assert result['status'] == 'CONFIRMED'
    release = data('POST', '/admin/releases', {k: active[k] for k in ('realPublicationId', 'catalogPublicationId', 'gameSnapshotId')} |
                   {'identityMappingVersion': version})
    report['releaseId'] = release['releaseId']
    fixed = {'releaseId': release['releaseId']}
    listing = linked_rows(lambda path: data('GET', path), fixed)
    assert {(r['gamePlayerId'], r['realPlayerId']) for r in listing} == set(pairs)
    for row in reviewed:
        detail = data('GET', '/player-profiles/' + row['gamePlayerId'] + '?' + urlencode(fixed))
        assert detail['identity']['realPlayerId'] == row['realPlayerId']
        assert detail['identity']['gamePlayerId'] == row['gamePlayerId']
        assert detail['real'] is not None and detail['game'] is not None
        assert normalize(detail['real']['name']) == normalize(row['name'])
        assert normalize(detail['game']['name']) == normalize(row['name'])
    assert data('GET', '/releases/active')['releaseId'] == active['releaseId']
    activated = data('POST', '/admin/releases/' + release['releaseId'] + '/activate',
                     {'expectedVersion': active['version'], 'idempotencyKey': str(uuid.uuid4())})
    assert activated['releaseId'] == release['releaseId']
    after = data('GET', '/player-profiles?source=LINKED&pageSize=100')
    assert after['total'] == len(pairs)
    report.update(status='VERIFIED_AND_ACTIVE', mergedPairs=len(pairs), checks=['unique manifest', 'existing confirmed preserved',
                  'single linked row per pair across all pages', 'both source details', 'fixed published sources', 'activation readback'])
    report_file.write_bytes((json.dumps(report, ensure_ascii=False, indent=2) + '\n').encode('utf-8'))
    print(json.dumps({'target': args.target, 'mergedPairs': len(pairs), 'status': report['status']}), flush=True)


if __name__ == '__main__':
    main()
