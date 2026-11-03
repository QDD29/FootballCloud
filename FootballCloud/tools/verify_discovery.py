"""Read-only integration regression for real discovery and FC multi-range queries."""
import json
from urllib.parse import urlencode, quote
from http_client import Client, ROOT


def main():
    client = Client()
    checks = []
    def check(name, condition):
        if not condition:
            raise AssertionError(name)
        checks.append(name)
    def get(path, **params):
        return client.call('GET', path + ('?' + urlencode(params) if params else ''))
    def items(response):
        data = response['data']
        return data if isinstance(data, list) else data.get('items', data.get('entries', []))
    def all_rows(path, **params):
        rows = []
        for page in range(1, 101):
            response = get(path, **dict(params, page=page, pageSize=100))
            part = items(response); rows.extend(part)
            total = response.get('meta', {}).get('total', response['data'].get('total') if isinstance(response['data'], dict) else None)
            if len(part) < 100 or total is not None and len(rows) >= int(total):
                return rows
        raise AssertionError('Pagination did not terminate')
    active = get('/releases/active')['data']
    check('Published data available', bool(active.get('releaseId')))
    seasons = items(get('/seasons', competitionId='REAL:PL:COMP:PL', pageSize=100))
    season = seasons[0]['id']
    stages = items(get('/stages', seasonId=season, pageSize=100))
    common = {'seasonId': season, 'stageId': stages[0]['id']}
    player = items(get('/players', seasonId=season, q='Haaland'))[0]
    player_id = player['id']
    stats = get('/players/' + quote(player_id, safe='') + '/statistics', **common)['data']
    totals = stats['fplDerived']
    check('Extended player metrics available', all(totals.get(k) is not None for k in ['starts','yellowCards','redCards','saves','fplCleanSheets','expectedGoals','expectedAssists']))
    expected_matches = {row['matchId'] for row in stats['playerMatches'] if row.get('minutes') is not None and row['minutes'] > 0}
    searched = all_rows('/matches', **common, q='Haaland')
    check('Match search equals actual appearances', {row['id'] for row in searched} == expected_matches)
    check('Minute-positive appearances counted consistently', len(searched) == totals['appearancesMinutesPositive'])
    clubs = items(get('/teams', seasonId=season, q='Semenyo', pageSize=100))
    check('Season player search includes multiple clubs', len(clubs) >= 2)
    city = items(get('/teams', seasonId=season, q='曼城', pageSize=100))
    check('Chinese team alias search', len(city) == 1)
    overview = get('/teams/' + quote(city[0]['id'], safe=''), seasonId=season)['data']['statistics']
    check('Team standings enriched', overview['standings']['played'] == 38)
    possession = overview['teamMetrics']['possessionPercentage']
    check('Possession mean has coverage and scale', possession['aggregation'] == 'AVERAGE' and 0 <= possession['value'] <= 100 and possession['knownRows'] == 38)
    sorted_players = all_rows('/players', seasonId=season, sort='goals', order='desc')
    values = [(row.get('statistics') or {}).get('goals') for row in sorted_players]
    known = [value for value in values if value is not None]
    check('Global real-player metric sort before pagination', known == sorted(known, reverse=True))
    check('Sorted real players retain full catalog', len(sorted_players) == 884)
    full_board = all_rows('/leaderboards', **common, metricDefinitionId='FPL_GOALS')
    match_board = items(get('/leaderboards', **common, metricDefinitionId='FPL_GOALS', q='Haaland', pageSize=20))
    by_player = {row['playerId']: row for row in full_board}
    check('Ranking search retains global rank', bool(match_board) and all(row['rank'] == by_player[row['playerId']]['rank'] for row in match_board))
    check('Ranking search provides original page', all(row['targetPage'] == (row['ordinal']-1)//20+1 for row in match_board))
    snap = active['gameSnapshotId']
    games = all_rows('/game/players', snapshotId=snap, sortBy='stamina', sortDirection='desc')
    check('Full FC directory retained', len(games) == 546)
    stamina = [row['numericAttributes']['stamina'] for row in games]
    check('FC sort applies across pages', stamina == sorted(stamina, reverse=True))
    ranges = [{'code':'acceleration','min':70,'max':95},{'code':'stamina','min':75,'max':95}]
    expected = {row['gamePlayerId'] for row in games if all(row['numericAttributes'].get(rule['code']) is not None and rule['min'] <= row['numericAttributes'][rule['code']] <= rule['max'] for rule in ranges)}
    filtered = all_rows('/game/players', snapshotId=snap, ranges=json.dumps(ranges), sortBy='stamina', sortDirection='desc')
    check('Multiple attribute ranges use AND across entire dataset', {row['gamePlayerId'] for row in filtered} == expected)
    second = items(get('/game/players', snapshotId=snap, sortBy='stamina', sortDirection='desc', page=2, pageSize=7))
    check('Direct FC page returns correct sorted slice', [row['gamePlayerId'] for row in second] == [row['gamePlayerId'] for row in games[7:14]])
    invalid = [{'code':'preferredfoot','min':0,'max':100}]
    response = client.call('GET', '/game/players?' + urlencode({'snapshotId':snap,'ranges':json.dumps(invalid)}), expect=422)
    check('Uninterpreted abilities rejected', response['error']['code'] == 'ATTRIBUTE_UNINTERPRETED')
    compare = client.call('POST','/game/player-comparisons',{'snapshotId':snap,'gamePlayerIds':[row['gamePlayerId'] for row in games[:3]],'attributeCodes':['acceleration','stamina']})['data']
    check('Three-player comparison aligned by identity', len(compare['players']) == 3 and all(len(row['values']) == 3 for row in compare['series']))
    check('Read-only checks preserve active release', get('/releases/active')['data']['releaseId'] == active['releaseId'])
    report = {'result':'PASS','checks':checks,'count':len(checks),'releaseId':active['releaseId'],'dataWrites':0,'counts':{'realPlayers':len(sorted_players),'gamePlayers':len(games),'searchedAppearances':len(searched),'combinedRangePlayers':len(filtered)}}
    out = ROOT/'audit/ux-20261018/discovery-api.json'
    out.parent.mkdir(parents=True,exist_ok=True)
    out.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False,indent=2))


if __name__ == '__main__':
    main()
