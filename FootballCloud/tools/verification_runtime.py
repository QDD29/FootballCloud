"""隔离交易验收共用的连接、系统时间和到期夹具。"""

from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import uuid
from urllib.parse import urlencode
import xml.etree.ElementTree as ET

from http_client import Client, ROOT


def runtime():
    local = ROOT / '.local'
    dev = json.loads((local / 'runtime.json').read_text(encoding='utf-8-sig'))
    test = json.loads((local / 'test-runtime.json').read_text(encoding='utf-8-sig'))
    database = test['testDatabase']
    port = int(test['tomcatHttpPort'])
    url = f'http://127.0.0.1:{port}/football-portal/api/v1'
    if not re.fullmatch(r'[A-Za-z0-9_]+', database) or database != dev['testDatabase']:
        raise RuntimeError('验收库必须与本机配置的 testDatabase 一致')
    if database == dev['database'] or port == int(dev.get('tomcatHttpPort') or 8088):
        raise RuntimeError('验收库和门户端口必须与开发环境隔离')
    if os.environ.get('FOOTBALL_API_BASE_URL', url).rstrip('/') != url:
        raise RuntimeError('验收地址必须指向本机配置的测试门户')
    mysql_port = int(dev.get('mysqlPort') or 3306)
    xml = ET.parse(os.path.join(test['wildflyBase'], 'configuration', 'standalone.xml'))
    urls = [node.text or '' for node in xml.iter() if node.tag.endswith('}connection-url')]
    if not any(value.startswith(f'jdbc:mysql://127.0.0.1:{mysql_port}/{database}?') for value in urls):
        raise RuntimeError('验收 WildFly 数据源与测试库不一致')
    return url, database


class TestClient(Client):
    def __init__(self):
        super().__init__()
        self.base, _ = runtime()

    def call(self, method, path, body=None, expect=200):
        if not path.startswith('/'):
            raise ValueError('验收请求必须使用项目内的 API 路径')
        return super().call(method, path, body, expect)


def server_time(client, root):
    value = client.call('GET', root + '/clock')['data']['currentTime']
    if isinstance(value, (float, int)):
        return datetime.fromtimestamp(value / 1000, timezone.utc)
    return datetime.fromisoformat(value.replace('Z', '+00:00'))


def after_days(clock, days):
    return (clock + timedelta(days=days)).isoformat().replace('+00:00', 'Z')


def rejected_clock(client, root, expected_version):
    body = {'expectedVersion': expected_version, 'idempotencyKey': str(uuid.uuid4()),
            'newTime': after_days(server_time(client, root), 1)}
    result = client.call('POST', root + '/clock', body, expect=400)
    assert result['error']['code'] == 'INVALID_INPUT', result
    return body


def fixture_sql(statement):
    from database import cfg, mysql_port, option_value

    database = runtime()[1]
    local = ROOT / '.local'
    # MySQL 5.7 on Windows can fail to read a full option-file path containing Chinese characters.
    with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8', suffix='.ini', dir=local, delete=False) as config:
        config.write('[client]\nuser=' + option_value(cfg['dbUser']) + '\npassword=' + option_value(cfg['dbPassword']) + '\n')
    options = Path(config.name)
    try:
        command = [str(Path(cfg['mysqlHome']) / 'bin' / 'mysql.exe'), '--defaults-extra-file=./' + options.name,
                   '--protocol=TCP', '--host=127.0.0.1', f'--port={mysql_port()}', '--batch', '--raw', database]
        result = subprocess.run(command, cwd=local, input=statement, encoding='utf-8', capture_output=True)
        if result.returncode:
            raise RuntimeError(result.stderr.replace(cfg['dbPassword'], '[REDACTED]').strip())
        return result.stdout
    finally:
        options.unlink()


def mark_due(client, root, kind, ids):
    """只调整本次用例创建的指定记录，业务动作仍走真实 HTTP 接口。"""
    table, column = {'offer': ('sim_offer', 'expiresAt'), 'loan': ('sim_loan', 'endsAt')}[kind]
    scenario = root.removeprefix('/scenarios/')
    if not ids or not all(re.fullmatch(r'[A-Za-z0-9_-]+', value) for value in [scenario, *ids]):
        raise ValueError('夹具记录标识无效')
    due = int(server_time(client, root).timestamp() * 1000) - 60000
    quoted_ids = ','.join(f"'{value}'" for value in ids)
    where = f"scenarioId='{scenario}' AND id IN ({quoted_ids})"
    result = fixture_sql(f'UPDATE {table} SET {column}={due} WHERE {where}; SELECT ROW_COUNT();')
    assert int(result.splitlines()[-1]) == len(ids), f'{kind}: 到期夹具更新行数不符'


def return_loan(client, root, loan_id, club_id):
    path = root + '/loans/' + loan_id + '/return'
    body = {'actingClub': club_id, 'idempotencyKey': str(uuid.uuid4())}
    result = client.call('POST', path, body)['data']
    assert client.call('POST', path, body)['data'] == result, '退租回执应可原样重放'
    return result


def prepare_trade_club(client, root, club_id, workspace_id):
    """选中真实阵容并显式确认验收预算。"""
    roster = client.call('GET', root + '/roster?' + urlencode({'actingClub': club_id, 'pageSize': 100}))['data']
    assert len(roster) >= 11, '验收球队需要至少 11 名可用球员'
    slots = [{'slot': f'S{index}', 'playerId': player['id'], 'starter': True}
             for index, player in enumerate(roster[:11], 1)]
    plan = client.call('POST', '/me/lineups', {
        'workspaceId': workspace_id, 'name': 'QA settlement lineup', 'contextType': 'SIMULATION',
        'contextId': root.removeprefix('/scenarios/'), 'actingClub': club_id,
        'formation': '4-2-3-1', 'slots': slots,
    })['data']
    client.call('POST', root + '/context', {'actingClub': club_id, 'lineupId': plan['id']})
    client.call('POST', root + '/finance', {
        'actingClub': club_id, 'initialBudget': '2000000000.00', 'idempotencyKey': str(uuid.uuid4()),
    })


def agreement():
    return {'annualSalary': '20000000.00', 'contractYears': 3, 'squadRole': 'CORE',
            'signingFee': '0.00', 'agentFee': '0.00'}
