"""Read-only live regression for the published analytics API; never imports or writes business data."""
import json
from decimal import Decimal
from urllib.parse import urlencode, quote
from http_client import Client, ROOT


def main():
    client = Client()
    checks = []

    def check(name, condition):
        if not condition:
            raise AssertionError(name)
        checks.append(name)

    def get(path, expected=200, **params):
        return client.call('GET', path + ('?' + urlencode(params) if params else ''), expect=expected)

    health = get('/health')['data']
    release = health['release']
    common = {'releaseId': release['releaseId']}
    competition = get('/competitions', **common)['data'][0]['id']
    season = get('/seasons', **dict(common, competitionId=competition))['data'][0]['id']
    real = dict(common, domain='REAL', seasonId=season, x='expectedGoals', y='expectedAssists', minMinutes=900)
    data = get('/analytics/players', **real)['data']
    check('whole real cohort contains more than one directory page', len(data['points']) > 100)
    check('REAL versions remain pinned', data['version'] == release['realPublicationId'])
    check('all coordinates have known values and satisfy minutes', all(p['x'] is not None and p['y'] is not None and p['minutes'] >= 900 and p['id'].startswith('REAL:') for p in data['points']))
    check('eligible and excluded account for the whole directory', len(data['points']) + len(data['excluded']) == data['summary']['total'])
    check('representatives refer to real full-cohort points', set(data['representativeIds']).issubset({p['id'] for p in data['points']}))
    rates = get('/analytics/players', **dict(real, valueMode='per90'))['data']
    candidate = rates['points'][0]
    statistics = get('/players/' + quote(candidate['id'], safe='') + '/statistics', **dict(common, seasonId=season))['data']
    paired = [(Decimal(str(row['rawFields']['expected_goals'])), Decimal(str(row['minutes']))) for row in statistics['playerMatches']
              if row.get('minutes') is not None and row.get('rawFields', {}).get('expected_goals') not in (None, '')]
    denominator = sum((minutes for _, minutes in paired), Decimal(0))
    expected = sum((value for value, _ in paired), Decimal(0)) * 90 / denominator
    check('per90 matches same-source known-row numerator and denominator', abs(Decimal(str(candidate['x'])) - expected) < Decimal('0.00000001'))
    check('per90 publishes its actual denominator', Decimal(str(candidate['coverageX']['minutes'])) == denominator)
    archive = get('/analytics/players', **dict(real, x='plGoalAssists', y='plGoalAssists', minMinutes=0))['data']
    leaders = get('/leaderboards', **dict(common, seasonId=season, metricDefinitionId='PL_GOAL_ASSISTS', pageSize=100))['data']['entries']
    lookup = {p['id']: p['x'] for p in archive['points']}
    check('PL archive totals agree with independently served leaderboard', all(lookup.get(row['playerId']) == row['value'] for row in leaders))
    zeroes = get('/analytics/players', **dict(real, x='redCards', y='yellowCards', minMinutes=0))['data']
    check('known zero-valued records are retained', any(p['x'] == 0 for p in zeroes['points']))
    game_params = dict(common, domain='GAME', snapshotId=release['gameSnapshotId'], x='acceleration', y='finishing', minMinutes=0)
    game = get('/analytics/players', **game_params)['data']
    check('FC analyses the complete 546-player snapshot', len(game['points']) == 546)
    check('FC axes retain approved 0-100 values and GAME IDs', all(p['id'].startswith('GAME:') and 0 <= p['x'] <= 100 and 0 <= p['y'] <= 100 for p in game['points']))
    check('unverified FC positions are not guessed', all(p['position'] == 'UNKNOWN' for p in game['points']))
    three = get('/analytics/players', **dict(game_params, z='stamina'))['data']
    two_lookup = {p['id']: (p['x'], p['y']) for p in game['points']}
    check('three-dimensional coordinates preserve original X/Y', all(two_lookup[p['id']] == (p['x'], p['y']) and 0 <= p['z'] <= 100 for p in three['points']))
    get('/analytics/players', expected=400, **dict(game_params, valueMode='per90'))
    check('FC rejects fabricated per90 ratings', True)
    get('/analytics/players', expected=400, **dict(real, minMinutes=-1))
    check('invalid minute thresholds are rejected', True)
    get('/analytics/players', expected=422, **dict(game_params, x='preferredposition1'))
    check('uninterpreted FC codes are rejected as coordinates', True)
    final_release = get('/releases/active')['data']
    check('verification did not change the active release', final_release['releaseId'] == release['releaseId'])
    result = {'checks': checks, 'count': len(checks), 'realValid': len(data['points']), 'fcValid': len(game['points']), 'releaseId': release['releaseId']}
    output = ROOT / 'audit/analytics-20261019/api-verification.json'
    output.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps(result, ensure_ascii=False))


if __name__ == '__main__':
    main()
