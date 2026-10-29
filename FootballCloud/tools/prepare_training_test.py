"""Guards for an isolated player-training test runtime.

No database or service is modified by importing this module.
"""
import re
import socket
from pathlib import Path


def port_available(port):
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as probe:
        try:
            probe.bind(('127.0.0.1', port))
        except OSError:
            return False
        return True


def validate_config(*, host, mysql_port, schema, user, admin_file, test_root,
                    allowed_root, wildfly_http, wildfly_management, portal_port,
                    dev_schema, dev_user, dev_ports):
    if host != '127.0.0.1':
        raise ValueError('Only 127.0.0.1 is allowed')
    if not re.fullmatch(r'football_training_test_[0-9]{14}', schema) or schema == dev_schema:
        raise ValueError('Invalid or development schema')
    if not re.fullmatch(r'fc_train_[0-9]{14}', user) or user == dev_user:
        raise ValueError('Invalid or development user')
    root = Path(allowed_root).resolve()
    test = Path(test_root).resolve()
    admin = Path(admin_file).resolve()
    if root not in test.parents or root not in admin.parents or not admin.is_file():
        raise ValueError('Runtime and existing private administrator file must be inside the permitted root')
    if test.exists():
        raise ValueError('Test runtime already exists; refusing to overwrite')
    ports = (mysql_port, wildfly_http, wildfly_management, portal_port)
    if any(isinstance(p, bool) or not isinstance(p, int) or not 1 <= p <= 65535 for p in ports):
        raise ValueError('Invalid port')
    services = ports[1:]
    if len(set(ports)) != len(ports) or set(services) & set(dev_ports):
        raise ValueError('Test ports must be distinct from each other and the development runtime')
    if not all(port_available(port) for port in services):
        raise ValueError('One or more test ports are occupied')


def validate_unused_targets(schema_exists, user_exists):
    if schema_exists or user_exists:
        raise ValueError('Test schema or account already exists; refusing to overwrite')


def bootstrap_schema(execute, schema, user, password, migrations):
    """Create only a new, exclusively scoped test database; retain partial state on errors."""
    import hashlib
    import time
    if not re.fullmatch(r'football_training_test_[0-9]{14}', schema):
        raise ValueError('Invalid test schema')
    if not re.fullmatch(r'fc_train_[0-9]{14}', user) or not re.fullmatch(r'[A-Za-z0-9]{3,128}', password):
        raise ValueError('Invalid independent test account')
    schema_exists = execute("SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='"+schema+"'").strip() != '0'
    user_exists = execute("SELECT COUNT(*) FROM mysql.user WHERE User='"+user+"'").strip() != '0'
    validate_unused_targets(schema_exists, user_exists)
    ordered = sorted(map(Path, migrations), key=lambda p:p.name)
    if len({p.name for p in ordered}) != len(ordered): raise ValueError('Duplicate migration')
    for path in ordered:
        if not re.fullmatch(r'V[0-9]{3}__[A-Za-z0-9_]+\.sql',path.name) or not path.is_file():
            raise ValueError('Invalid migration file')
    execute('CREATE DATABASE `'+schema+'` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci')
    execute("CREATE USER '"+user+"'@'127.0.0.1' IDENTIFIED BY '"+password+"'")
    execute("GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON `"+schema+"`.* TO '"+user+"'@'127.0.0.1'")
    for path in ordered:
        execute(path.read_text(encoding='utf-8-sig'), schema)
    if ordered:
        execute('CREATE TABLE IF NOT EXISTS meta_schema_migration (filename VARCHAR(180) NOT NULL PRIMARY KEY, checksum VARCHAR(64) NOT NULL, appliedAt BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci',schema)
        for path in ordered:
            checksum=hashlib.sha256(path.read_bytes()).hexdigest()
            execute("INSERT INTO meta_schema_migration(filename,checksum,appliedAt) VALUES ('"+path.name+"','"+checksum+"',"+str(int(time.time()*1000))+")",schema)


def validate_test_grants(grants, schema):
    if not grants: raise ValueError('Test account has no readable grants')
    own = '`'+schema+'`.*'
    has_schema=False
    for grant in grants:
        upper=grant.upper()
        if ' WITH GRANT OPTION' in upper: raise ValueError('Test account may not delegate privileges')
        if re.match(r'^GRANT USAGE ON \*\.\* TO ',upper): continue
        if ' ON '+own+' TO ' in grant:
            has_schema=True
            continue
        raise ValueError('Test account has privileges outside its own schema')
    if not has_schema: raise ValueError('Test account has no schema grant')

def main():
    import argparse
    import json
    import secrets
    import subprocess
    from datetime import datetime

    project = Path(__file__).resolve().parents[1]
    workspace = Path(__file__).resolve().parents[3]
    config_path = project / '.local' / 'runtime.json'
    dev = json.loads(config_path.read_text(encoding='utf-8-sig'))
    parser = argparse.ArgumentParser(description='Create a fresh isolated training test database; never overwrite an existing target.')
    parser.add_argument('--host', required=True)
    parser.add_argument('--mysql-port', required=True, type=int)
    parser.add_argument('--admin-file', required=True, type=Path, help='Physical private admin file on E:')
    parser.add_argument('--admin-alias', required=True, help='Q: alias to the same file, required by MySQL 5.7')
    parser.add_argument('--schema', required=True)
    parser.add_argument('--user', required=True)
    parser.add_argument('--test-root', required=True, type=Path)
    args = parser.parse_args()
    if str(args.admin_file.resolve().drive).upper() != 'E:' or str(workspace.drive).upper() != 'E:':
        raise ValueError('Training runtime and private credentials must be on E:')
    expected_admin = workspace / 'FootballCloud-environment' / 'runtime' / 'mysql-root.cnf'
    if args.admin_file.resolve() != expected_admin.resolve() or args.admin_alias.lower() != r'q:\mysql-root.cnf':
        raise ValueError('Administrator option file does not match the approved local alias')
    expected_root = project / '.runtime' / 'training-test'
    if args.test_root.resolve() != expected_root.resolve():
        raise ValueError('Unexpected test runtime directory')
    metadata_path = project / '.local' / 'training-test-runtime.json'
    if metadata_path.exists(): raise ValueError('Test runtime metadata already exists; refusing to overwrite')
    validate_config(host=args.host,mysql_port=args.mysql_port,schema=args.schema,user=args.user,
                    admin_file=args.admin_file,test_root=args.test_root,allowed_root=workspace,
                    wildfly_http=18090,wildfly_management=19991,portal_port=18098,
                    dev_schema=dev['database'],dev_user=dev['dbUser'],
                    dev_ports={int(dev['wildflyHttpPort']),int(dev['wildflyManagementPort']),int(dev['tomcatHttpPort'])})
    if args.mysql_port != int(dev['mysqlPort']): raise ValueError('Unexpected MySQL instance')
    for port in (20003,18019,18453,14722,14723):
        if not port_available(port): raise ValueError('A reserved test WildFly port is occupied')
    client = Path(dev['mysqlHome']) / 'bin' / 'mysql.exe'
    if not client.is_file() or not Path(args.admin_alias).is_file(): raise ValueError('MySQL executable or private alias is unavailable')
    def execute(sql, schema=None):
        cmd=[str(client),'--defaults-extra-file='+args.admin_alias,'--protocol=TCP','--host=127.0.0.1',
             '--port='+str(args.mysql_port),'--batch','--skip-column-names','--raw']
        if schema: cmd.append(schema)
        result=subprocess.run(cmd,input=sql,encoding='utf-8',stdout=subprocess.PIPE,stderr=subprocess.PIPE)
        if result.returncode: raise RuntimeError('MySQL test setup failed; partial state retained, inspect local server logs')
        return result.stdout
    instance=execute('SELECT VERSION(),@@port,@@basedir,@@datadir;').strip().split('\t')
    if len(instance)!=4 or instance[0]!='5.7.44' or instance[1]!=str(args.mysql_port) or instance[2].replace('\\','/').rstrip('/').lower()!='q:/mysql-5.7.44' or instance[3].replace('\\','/').rstrip('/').lower()!='q:/mysql-data':
        raise ValueError('MySQL instance identity mismatch')
    migrations=sorted((project/'football-persistence/src/main/resources/db/migration').glob('V0*.sql'))
    migrations=[p for p in migrations if p.name[:4] in ['V%03d' % n for n in range(1,16)]]
    if len(migrations)!=15: raise ValueError('Expected migrations V001 through V015')
    password=secrets.token_hex(24)
    args.test_root.mkdir(parents=True,exist_ok=False)
    metadata={'schema':args.schema,'dbUser':args.user,'dbPassword':password,'mysqlPort':args.mysql_port,
              'testRoot':str(args.test_root.resolve()),'host':'127.0.0.1','wildflyHttpPort':18090,
              'wildflyManagementPort':19991,'tomcatHttpPort':18098,'state':'database-creating',
              'url':'http://127.0.0.1:18098/football-portal/'}
    metadata_path.write_text(json.dumps(metadata,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    bootstrap_schema(execute,args.schema,args.user,password,migrations)
    if execute('SELECT DATABASE()',args.schema).strip()!=args.schema:
        raise RuntimeError('Test database identity check failed')
    metadata['state']='database-ready'
    metadata_path.write_text(json.dumps(metadata,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print('Isolated test database created and V001–V015 recorded; server staging remains pending.')


if __name__ == '__main__':
    main()
