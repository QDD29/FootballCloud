"""Read-only consistent backup of the development schema before V016."""
import hashlib
import json
import re
import subprocess
from datetime import datetime
from pathlib import Path


def main():
    project = Path(__file__).resolve().parents[1]
    config = json.loads((project / '.local/runtime.json').read_text(encoding='utf-8-sig'))
    schema = config['database']
    if not re.fullmatch(r'[A-Za-z0-9_]+', schema) or config['mysqlPort'] != 3308:
        raise ValueError('Unexpected development database target')
    mysql = Path(config['mysqlHome']) / 'bin/mysql.exe'
    dump_tool = Path(config['mysqlHome']) / 'bin/mysqldump.exe'
    option = Path('Q:/mysql-root.cnf')
    if not mysql.is_file() or not dump_tool.is_file() or not option.is_file():
        raise ValueError('Expected dedicated E: MySQL executable or credential alias missing')
    common = ['--defaults-extra-file=Q:/mysql-root.cnf', '--protocol=TCP', '--host=127.0.0.1', '--port=3308']
    result = subprocess.run([str(mysql), *common, '--batch', '--skip-column-names', '--raw'],
                            input="SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='" + schema + "' AND TABLE_TYPE='BASE TABLE' AND ENGINE<>'InnoDB';\nSELECT COUNT(*) FROM `" + schema + "`.meta_schema_migration WHERE filename='V016__player_training.sql';",
                            text=True, encoding='utf-8', capture_output=True)
    if result.returncode or result.stdout.strip().splitlines() != ['0', '0']:
        raise ValueError('Development schema is nontransactional or V016 is already recorded')
    folder = project / '.runtime/backups' / ('training-pre-v016-' + datetime.now().strftime('%Y%m%d-%H%M%S'))
    folder.mkdir(parents=True, exist_ok=False)
    dump = folder / (schema + '.sql')
    command = [str(dump_tool), *common, '--single-transaction', '--quick', '--skip-lock-tables', '--no-tablespaces',
               '--hex-blob', '--default-character-set=utf8mb4', schema]
    with dump.open('wb') as output:
        completed = subprocess.run(command, stdout=output, stderr=subprocess.PIPE)
    if completed.returncode or dump.stat().st_size < 1024:
        raise RuntimeError('Development backup failed; partial file retained in E: backup folder')
    digest = hashlib.sha256()
    with dump.open('rb') as source:
        for block in iter(lambda: source.read(1048576), b''):
            digest.update(block)
    manifest = {'database': schema, 'dump': str(dump), 'bytes': dump.stat().st_size,
                'sha256': digest.hexdigest(), 'createdAt': datetime.now().isoformat(),
                'method': 'mysqldump --single-transaction; all base tables InnoDB; no development writes'}
    (folder / 'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('Verified development backup on E: ' + str(dump) + ' (' + str(manifest['bytes']) + ' bytes).')


if __name__ == '__main__':
    main()
