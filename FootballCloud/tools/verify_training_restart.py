"""Read-only recovery check after restarting only the isolated training services."""
import json
from pathlib import Path
from urllib.parse import urlencode
from http_client import Client, ROOT
from verify_training import guard, rows


def main():
    meta, _ = guard()
    private = ROOT / '.runtime/training-test/restart-qa.json'
    if private.resolve().parent != (ROOT / '.runtime/training-test').resolve():
        raise ValueError('Unexpected private acceptance fixture path')
    fixture = json.loads(private.read_text(encoding='utf-8'))
    client = Client(); client.base = meta['url'].rstrip('/') + '/api/v1'
    client.login(fixture['username'], fixture['password'])
    prefix = '/me/lineup-saves/' + fixture['saveId'] + '/training'
    history = rows(client.call('GET', prefix + '?' + urlencode({'playerId': fixture['playerId']}))['data'])
    ability = client.call('GET', prefix + '/players/' + fixture['playerId'] + '/abilities')['data']
    if not any(item['id'] == fixture['trainingId'] and item['status'] == 'COMPLETED' for item in history):
        raise AssertionError('Completed training was not restored from the test database')
    if ability['attributes']['finishing']['simulationBonus'] != fixture['expectedBonus']:
        raise AssertionError('Simulated ability gain was not restored after restart')
    report_path = ROOT / '.runtime/training-test/acceptance.json'
    report = json.loads(report_path.read_text(encoding='utf-8'))
    report['checks'].append({'name': 'test service restart restores training and bonus', 'result': 'PASS'})
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('PASS: isolated service restart restored completed training and simulated gain')


if __name__ == '__main__':
    main()
