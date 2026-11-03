"""Plan a fixed trade-backup recovery; write only with --restore-isolated.

No runtime switch, grants, service control, overwrite, or automatic cleanup.
The retained recovery schema must be reviewed before any separately authorized cutover.
"""
import argparse
import hashlib
import json
import re
import secrets
import sys
import time
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BACKUP_REL = '.runtime/backups/trade-pre-v003-20261019-161817/before-v003.sql'
BACKUP_SHA = '89e03d8b064b6e716fc907f5fd1f9202b7d739714e96c1aec7ab9a5a6eb3eddb'
MIGRATIONS = (
    'V001__initial.sql', 'V002__simulation_initialization_evidence.sql',
    'V003__trade_finance_contracts.sql', 'V004__trade_audit_events.sql',
    'V005__trade_exchange_clauses.sql', 'V006__trade_cash_direction.sql',
    'V007__club_ai_personality.sql', 'V008__loan_salary_share.sql',
    'V009__loan_contract_commitment.sql', 'V010__simulation_player_contract_profile.sql',
    'V011__schema_migration_history.sql', 'V012__trade_engine_config_snapshot.sql')
BASELINE_SHA = {
    'V001__initial.sql': 'ba2d2dcc750658c0996f686b8420ef19aebd91a99fc815650f68df30a3b4dff2',
    'V002__simulation_initialization_evidence.sql': '2fb524cc57ab3de247c9f4073dbf0d08b38351d97cc12dae927d0c42d9da36e1'}
MIGRATION_DIR = ROOT / 'football-persistence/src/main/resources/db/migration'
TRACKING = (
    'CREATE TABLE IF NOT EXISTS meta_schema_migration ('
    'filename VARCHAR(180) NOT NULL PRIMARY KEY,checksum VARCHAR(64) NOT NULL,'
    'appliedAt BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 '
    'COLLATE=utf8mb4_unicode_ci;')
# String data is masked before inspecting SQL; dump rows are never logged.
SQL_TOKEN = re.compile(r"'(?:[^'\\]|\\.)*'|\"(?:[^\"\\]|\\.)*\"|"
                       r'/\*!\d*\s*([\s\S]*?)\*/|/\*[\s\S]*?\*/|--[^\n]*|\#[^\n]*')


def sql_shape(sql):
    return SQL_TOKEN.sub(lambda m: m.group(1) if m.group(1) is not None else ' ', sql)


def reject_database_escape(shape):
    if re.search(r'\b(?:CREATE|ALTER|DROP)\s+(?:DATABASE|SCHEMA)\b|'
                 r'(?:^|;)\s*(?:USE|SOURCE|CONNECT|DELIMITER)\b|'
                 r'\b(?:CREATE|ALTER|DROP)\s+USER\b|\b(?:GRANT|REVOKE)\b|'
                 r'\b(?:INTO\s+(?:OUTFILE|DUMPFILE)|LOAD\s+DATA)\b|'
                 r'`[^`]+`\s*\.\s*`|(?:^|;)\s*\\', shape, re.I):
        raise ValueError('SQL contains a database, account, cross-schema, or client directive')
    # Unquoted qualified table names also cannot target another schema.
    if re.search(r'\b(?:TABLE|INTO|UPDATE|REFERENCES|FROM|JOIN)\s+'
                 r'(?:IF\s+(?:NOT\s+)?EXISTS\s+)?[A-Za-z_][A-Za-z0-9_]*\s*\.', shape, re.I):
        raise ValueError('SQL contains a qualified table reference')


def validate_schema_name(value):
    if not isinstance(value, str) or not re.fullmatch(r'[A-Za-z][A-Za-z0-9_]{0,63}', value):
        raise ValueError('Configured schema name must be a safe MySQL identifier')
    return value


def verify_checksum(raw):
    if hashlib.sha256(raw).hexdigest() != BACKUP_SHA:
        raise ValueError('Fixed backup checksum mismatch; recovery refused')


def recovery_schema(development, test, suffix=None):
    validate_schema_name(development)
    validate_schema_name(test)
    suffix = suffix or datetime.now().strftime('%Y%m%d_%H%M%S')+'_'+secrets.token_hex(3)
    if not re.fullmatch(r'\d{8}_\d{6}_[a-f0-9]{6}', suffix):
        raise ValueError('Recovery suffix must be generated time plus safe random suffix')
    name = validate_schema_name(development+'_recovery_'+suffix)
    if name in (development, test):
        raise ValueError('Recovery target cannot equal development or test')
    return name


def verify_backup(path=None):
    expected = (ROOT / BACKUP_REL).absolute()
    candidate = Path(path) if path is not None else expected
    if candidate.resolve() != expected or not expected.is_file():
        raise ValueError('Only the fixed project backup path is accepted')
    raw = expected.read_bytes()
    verify_checksum(raw)
    sql = raw.decode('utf-8-sig')
    # This approved --skip-comments dump starts with charset preservation, not a banner.
    if not sql.lstrip().startswith('/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;'):
        raise ValueError('Approved mysqldump SQL header is missing')
    shape = sql_shape(sql)
    reject_database_escape(shape)
    tables = re.findall(r'\bCREATE\s+TABLE\s+`([a-z0-9_]+)`', shape, re.I)
    if len(tables) != 40 or len(set(tables)) != 40 or 'initializationEvidence' not in shape:
        raise ValueError('Backup does not contain the expected 40-table V001/V002 baseline')
    counts = {table: 0 for table in tables}
    for insert in re.finditer(r'\bINSERT\s+INTO\s+`([a-z0-9_]+)`\s+VALUES\s+([^;]+);', shape, re.I):
        table, values = insert.groups()
        if table not in counts:
            raise ValueError('Dump insert refers to a table outside its baseline')
        counts[table] += values.count('(')
    for table, expected_count in {'game_player': 546, 'real_match': 380,
                                   'game_attribute_value': 81354, 'sim_scenario': 0,
                                   'sim_offer': 0, 'sim_transfer': 0, 'usr_lineup': 0}.items():
        if counts.get(table) != expected_count:
            raise ValueError('Backup baseline count mismatch: '+table)
    # Empty, newly created schemas never need DROP TABLE from mysqldump.
    sql, removed = re.subn(r'^DROP TABLE IF EXISTS `[a-z0-9_]+`;\s*$', '', sql, flags=re.M)
    if removed != 40 or re.search(r'\b(?:DROP|TRUNCATE|DELETE)\b', sql_shape(sql), re.I):
        raise ValueError('Unexpected destructive SQL remains in the import')
    return sql, counts


def migration_inputs():
    rows = []
    for name in MIGRATIONS:
        path = MIGRATION_DIR / name
        raw = path.read_bytes()
        checksum = hashlib.sha256(raw).hexdigest()
        if name in BASELINE_SHA and checksum != BASELINE_SHA[name]:
            raise ValueError('Baseline migration no longer matches the approved backup: '+name)
        sql = raw.decode('utf-8-sig')
        shape = sql_shape(sql)
        reject_database_escape(shape)
        if re.search(r'\b(?:DROP|TRUNCATE|DELETE|RENAME)\b', shape, re.I):
            raise ValueError('Destructive migration is not allowed: '+name)
        rows.append({'filename': name, 'sha256': checksum, 'sql': sql})
    return rows


def require_empty_new_target(run, name, development, test):
    validate_schema_name(name)
    if not re.fullmatch(re.escape(development)+r'_recovery_\d{8}_\d{6}_[a-f0-9]{6}', name) or name in (development, test):
        raise ValueError('Unsafe recovery target')
    output = run("SELECT COUNT(*) AS total FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='"+name+"';", admin=True)
    if output.strip().splitlines()[-1] != '0':
        raise ValueError('Recovery schema already exists; refusing overwrite or cleanup')


def table_counts(run, schema, tables):
    sql = ' UNION ALL '.join("SELECT '"+name+"' AS table_name,COUNT(*) AS total FROM `"+name+'`' for name in tables)+';'
    output = run(sql, admin=True, database=schema)
    return {row.split('\t')[0]: int(row.split('\t')[1]) for row in output.strip().splitlines()[1:]}


def restore_isolated(run, schema, development, test, sql, counts, migrations):
    require_empty_new_target(run, schema, development, test)
    # CREATE without IF NOT EXISTS is a second, atomic refusal if another creator races us.
    run('CREATE DATABASE `'+schema+'` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;', admin=True)
    run(sql, admin=True, database=schema)
    if table_counts(run, schema, sorted(counts)) != counts:
        raise RuntimeError('Recovered baseline row counts differ; isolated schema retained for inspection')
    total = run("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE';", admin=True, database=schema)
    players = run("SELECT COUNT(*) FROM catalog_entry WHERE kind='PLAYER';", admin=True, database=schema)
    if total.strip().splitlines()[-1] != '40' or players.strip().splitlines()[-1] != '884':
        raise RuntimeError('Recovered baseline table/catalog counts differ; isolated schema retained')
    run(TRACKING, admin=True, database=schema)
    for index, row in enumerate(migrations):
        if index >= 2:
            run(row['sql'], admin=True, database=schema)
        run("INSERT INTO meta_schema_migration(filename,checksum,appliedAt) VALUES ('"+
            row['filename']+"','"+row['sha256']+"',"+str(int(time.time()*1000))+");", admin=True, database=schema)
    final = run("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE';", admin=True, database=schema)
    history = run('SELECT filename,checksum FROM meta_schema_migration ORDER BY filename;', admin=True, database=schema)
    recorded = [line.split('\t') for line in history.strip().splitlines()[1:]]
    if final.strip().splitlines()[-1] != '51' or recorded != [[r['filename'], r['sha256']] for r in migrations]:
        raise RuntimeError('Upgraded recovery schema/history mismatch; isolated schema retained')
    if table_counts(run, schema, sorted(counts)) != counts:
        raise RuntimeError('Baseline data changed during additive migrations; isolated schema retained')


def self_test():
    # No database import or calls: malicious shape, target and collision guards are pure checks.
    def refused(action):
        try:
            action()
        except ValueError:
            return
        raise AssertionError('Expected strict refusal')
    for sql in ('CREATE DATABASE other;', '/*!50000 USE other */;', 'DROP SCHEMA other;',
                'INSERT INTO `dev`.`sim_offer` VALUES (1);', 'GRANT ALL ON x.* TO someone;',
                'INSERT INTO dev.sim_offer VALUES (1);', 'SOURCE other.sql;', '\\connect dev'):
        refused(lambda sql=sql: reject_database_escape(sql_shape(sql)))
    reject_database_escape(sql_shape("INSERT INTO `safe` VALUES ('USE dev; CREATE DATABASE bad;');"))
    refused(lambda: recovery_schema('dev','test','bad'))
    refused(lambda: recovery_schema('dev;DROP','test'))
    refused(lambda: verify_backup(ROOT/'outside.sql'))
    refused(lambda: verify_checksum(b'altered backup'))
    name = recovery_schema('dev', 'test', '20261020_120000_abcdef')
    calls = []
    def existing(sql, **kwargs):
        calls.append(sql)
        return 'total\n1\n'
    refused(lambda: require_empty_new_target(existing,name,'dev','test'))
    assert len(calls)==1 and calls[0].startswith('SELECT ')
    refused(lambda: require_empty_new_target(existing,'dev','dev','test'))
    assert len(calls)==1
    print('PASS: pure SQL/path/schema/collision guards; no database connection or restoration')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--restore-isolated', action='store_true', help='Create a new recovery schema; never switch the application')
    parser.add_argument('--self-test', action='store_true', help='Test pure refusal guards only; no DB connection')
    args = parser.parse_args()
    if args.self_test:
        if args.restore_isolated:
            parser.error('--self-test cannot be combined with --restore-isolated')
        self_test()
        return
    sql, counts = verify_backup()
    migrations = migration_inputs()
    config = json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
    development, test = config['database'], config['testDatabase']
    schema = recovery_schema(development,test)
    plan = {'mode':'ISOLATED_RESTORE' if args.restore_isolated else 'READ_ONLY_PLAN',
            'backup':BACKUP_REL,'sha256':BACKUP_SHA,'backupHeaderVerified':True,
            'baselineTables':len(counts),'baselineRowCounts':counts,'recoverySchema':schema,
            'migrations':[{'filename':r['filename'],'sha256':r['sha256'],
                           'action':'BASELINE_RECORD_ONLY' if i<2 else 'REPLAY'} for i,r in enumerate(migrations)],
            'expectedFinalTables':51,'databaseAccess':bool(args.restore_isolated),
            'runtimeSwitch':False,'accountChanges':False,'automaticCleanup':False,
            'steps':['Verify fixed backup and SQL boundary; refuse existing schema',
                     'Create new isolated schema; import without DROP; verify all 40 baseline table counts',
                     'Record V001/V002 baseline; apply V003-V012 and record exact migration SHA256',
                     'Verify 51 tables, history and unchanged baseline rows; retain schema',
                     'Review separately; cutover needs explicit human confirmation and current backup']}
    print(json.dumps(plan,ensure_ascii=False,indent=2),flush=True)
    if args.restore_isolated:
        from database import run
        try:
            restore_isolated(run,schema,development,test,sql,counts,migrations)
        except Exception:
            print('Recovery stopped. Any created isolated schema is retained: '+schema, file=sys.stderr)
            raise
        print('Isolated recovery verified; application unchanged. Retained schema: '+schema)


if __name__ == '__main__':
    if hasattr(sys.stdout,'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8')
    try:
        main()
    except (ValueError, RuntimeError, OSError) as error:
        # Never echo SQL, imported personal records, private paths or database credentials.
        print('Recovery refused or incomplete ('+type(error).__name__+'). Check the fixed backup, SQL guards, schema boundary and administrator access.',file=sys.stderr)
        sys.exit(1)
