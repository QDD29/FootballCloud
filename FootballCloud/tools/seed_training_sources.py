"""Copy published source tables from the local development DB into the empty test DB.

Only catalog, game, real and publication metadata are read from development.
All INSERT targets are the isolated test schema. No account or simulation rows are copied.
"""
import json
import re
import subprocess
from pathlib import Path

TABLES = ('catalog_source', 'catalog_entry', 'catalog_membership',
          'game_attribute_definition', 'game_player', 'game_team', 'game_snapshot',
          'game_player_snapshot', 'game_roster_snapshot', 'game_team_snapshot', 'game_attribute_value',
          'player_identity_match', 'meta_import_batch', 'meta_release', 'meta_release_receipt',
          'meta_artifact', 'meta_validation_issue',
          'real_match', 'real_player_match', 'real_player_season', 'real_team_match')


def main():
    project = Path(__file__).resolve().parents[1]
    meta = json.loads((project / '.local/training-test-runtime.json').read_text(encoding='utf-8'))
    dev = json.loads((project / '.local/runtime.json').read_text(encoding='utf-8-sig'))
    schema, source = meta['schema'], dev['database']
    if meta['state'] != 'database-ready' or not re.fullmatch(r'football_training_test_[0-9]{14}', schema) or schema == source:
        raise ValueError('An empty isolated test schema is required')
    if not re.fullmatch(r'[A-Za-z0-9_]+', source):
        raise ValueError('Unexpected development schema name')
    mysql = Path(dev['mysqlHome']) / 'bin/mysql.exe'
    alias = Path('Q:/mysql-root.cnf')
    if not mysql.is_file() or not alias.is_file():
        raise ValueError('Expected dedicated MySQL runtime or E: credential alias is unavailable')
    command = [str(mysql), '--defaults-extra-file=Q:/mysql-root.cnf', '--protocol=TCP', '--host=127.0.0.1',
               '--port=' + str(meta['mysqlPort']), '--batch', '--skip-column-names', '--raw']

    def sql(statement):
        result = subprocess.run(command, input=statement, text=True, encoding='utf-8', capture_output=True)
        if result.returncode:
            raise RuntimeError('Isolated source seeding failed; inspect test database and local MySQL log')
        return result.stdout.strip()

    quoted = lambda name: '`' + name + '`'
    checks = ','.join('(SELECT COUNT(*) FROM ' + quoted(schema) + '.' + quoted(table) + ')' for table in TABLES)
    counts = list(map(int, sql('SELECT ' + checks + ';').split('\t')))
    if len(counts) != len(TABLES) or any(counts):
        occupied = [table for table, count in zip(TABLES, counts) if count]
        raise ValueError('Test source tables are not empty; refusing to overwrite: ' + ', '.join(occupied))
    if sql('SELECT COUNT(*) FROM ' + quoted(schema) + '.meta_active_release WHERE id=\'active\' AND releaseId IS NULL AND version=0;') != '1':
        raise ValueError('Test active-release pointer is not in its untouched initial state')
    script = 'SET FOREIGN_KEY_CHECKS=0;\n' + '\n'.join(
        'INSERT INTO ' + quoted(schema) + '.' + quoted(table) + ' SELECT * FROM ' + quoted(source) + '.' + quoted(table) + ';'
        for table in TABLES) + '\nUPDATE ' + quoted(schema) + '.meta_active_release AS target JOIN ' + quoted(source) + '.meta_active_release AS origin ON target.id=origin.id SET target.releaseId=origin.releaseId,target.version=origin.version WHERE target.id=\'active\';\nSET FOREIGN_KEY_CHECKS=1;\n'
    sql(script)
    meta['state'] = 'sources-seeded'
    (project / '.local/training-test-runtime.json').write_text(json.dumps(meta, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('Published source tables copied into isolated test schema; private user and simulation tables remain empty.')


if __name__ == '__main__':
    main()
