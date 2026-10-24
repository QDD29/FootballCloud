"""Clone the project database and stage a separate local WildFly/Tomcat runtime.

The development database is read only. Existing nonempty test schemas and
existing test server directories are never overwritten or deleted.
"""

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOCAL = ROOT / ".local"
RUNTIME = ROOT / ".runtime"
DEV = json.loads((LOCAL / "runtime.json").read_text(encoding="utf-8"))
TEST_DB = DEV["testDatabase"]


def mysql_client_file():
    from database import mysql_port, option_value
    fd, name = tempfile.mkstemp(prefix="footballcloud-test-mysql-", suffix=".ini", dir=LOCAL)
    os.close(fd)
    path = Path(name)
    path.write_text("[client]\nuser="+option_value(DEV["dbUser"])+"\npassword="+option_value(DEV["dbPassword"])+"\nhost=127.0.0.1\nport="+str(mysql_port())+"\ndefault-character-set=utf8mb4\n", encoding="utf-8")
    return path


def db_query(option, sql, database=None):
    command = [str(Path(DEV["mysqlHome"]) / "bin" / "mysql.exe"), "--defaults-extra-file=" + str(option), "--batch", "--skip-column-names", "--raw"]
    if database:
        command.append(database)
    result = subprocess.run(command, input=sql, encoding="utf-8", capture_output=True)
    if result.returncode:
        raise RuntimeError("MySQL query failed: " + result.stderr.replace(DEV["dbPassword"], "[REDACTED]")[:400])
    return result.stdout.strip()


def schema_table_count(option, schema):
    if not re.fullmatch(r"[a-z0-9_]+", schema):
        raise ValueError("unsafe schema name")
    found = db_query(option, "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='%s';" % schema)
    if found != "1":
        raise RuntimeError("required schema is absent: " + schema)
    return int(db_query(option, "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='%s';" % schema))


def ensure_empty_target(option):
    exists = db_query(option, "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='%s';" % TEST_DB)
    if exists == "0":
        from database import run as admin_run
        sql = "CREATE DATABASE `%s` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\n" % TEST_DB
        sql += "GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON `%s`.* TO '%s'@'127.0.0.1';\n" % (TEST_DB, DEV["dbUser"])
        admin_run(sql, admin=True)
    tables = schema_table_count(option, TEST_DB)
    if tables:
        raise RuntimeError("acceptance schema already contains %d tables; clone refused without deletion" % tables)


def scan_dump(path):
    allowed = {"CREATE": 0, "INSERT": 0, "SET": 0, "ALTER": 0}
    verbs = {"CREATE", "INSERT", "SET", "ALTER", "DROP", "TRUNCATE", "LOCK", "UNLOCK", "DELETE", "UPDATE", "REPLACE", "LOAD", "GRANT", "REVOKE", "USE", "CALL", "DELIMITER"}
    head = re.compile(r"^\s*(?:/\*!\d+\s*)?([A-Za-z]+)\b", re.I)
    with path.open("r", encoding="utf-8", errors="replace") as stream:
        for line_number, line in enumerate(stream, 1):
            found = head.match(line)
            if not found:
                continue
            verb = found.group(1).upper()
            if verb not in verbs:
                continue
            if verb not in allowed:
                raise RuntimeError("dump contains prohibited %s statement at line %d" % (verb, line_number))
            if verb == "ALTER" and not re.match(r"^\s*ALTER\s+TABLE\s+`[^`]+`\s+(?:ENABLE|DISABLE)\s+KEYS\s*;", line, re.I):
                raise RuntimeError("dump contains unexpected ALTER statement at line %d" % line_number)
            allowed[verb] += 1
    if allowed["CREATE"] == 0 or allowed["INSERT"] == 0:
        raise RuntimeError("dump has no CREATE/INSERT statements")
    return allowed


def clone_database(option):
    source = DEV["database"]
    target = TEST_DB
    if source == target:
        raise RuntimeError("unexpected development/test schema configuration")
    source_tables = schema_table_count(option, source)
    if source_tables == 0:
        raise RuntimeError("development schema has no tables; refusing empty clone")
    ensure_empty_target(option)
    backup_dir = RUNTIME / "backups"
    backup_dir.mkdir(parents=True, exist_ok=True)
    backup = backup_dir / ("test-seed-" + datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S") + ".sql")
    dump = [str(Path(DEV["mysqlHome"]) / "bin" / "mysqldump.exe"), "--defaults-extra-file=" + str(option), "--single-transaction", "--skip-lock-tables", "--skip-add-locks", "--skip-add-drop-table", "--skip-disable-keys", "--no-tablespaces", "--hex-blob", "--set-charset", source]
    with backup.open("xb") as stream:
        result = subprocess.run(dump, stdout=stream, stderr=subprocess.PIPE)
    if result.returncode:
        raise RuntimeError("mysqldump failed; partial backup retained at %s: %s" % (backup, result.stderr.decode("utf-8", "replace").replace(DEV["dbPassword"], "[REDACTED]")[:400]))
    statements = scan_dump(backup)
    digest = hashlib.sha256()
    with backup.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    importer = [str(Path(DEV["mysqlHome"]) / "bin" / "mysql.exe"), "--defaults-extra-file=" + str(option), target]
    with backup.open("rb") as stream:
        result = subprocess.run(importer, stdin=stream, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if result.returncode:
        raise RuntimeError("test schema import failed; partial clone retained for inspection: " + result.stderr.decode("utf-8", "replace").replace(DEV["dbPassword"], "[REDACTED]")[:400])
    copied_tables = schema_table_count(option, target)
    if copied_tables != source_tables:
        raise RuntimeError("test clone table count mismatch: source=%d test=%d" % (source_tables, copied_tables))
    return {"backup": str(backup), "sha256": digest.hexdigest(), "bytes": backup.stat().st_size, "statementScan": statements,
            "sourceTables": source_tables, "testTables": copied_tables}


def copy_configuration(source, target):
    target.mkdir(parents=True)
    for path in source.iterdir():
        if path.is_file():
            shutil.copy2(path, target / path.name)


def stage_runtime(clone):
    wf = RUNTIME / "wildfly-test"
    tc = RUNTIME / "tomcat-test"
    if wf.exists() or tc.exists():
        raise RuntimeError("test server base already exists; refusing to overwrite its configuration or deployments")
    source_wf = Path(DEV["wildflyBase"])
    source_tc = Path(DEV["tomcatBase"])
    ear = source_wf / "deployments" / "football-paas.ear"
    driver = source_wf / "deployments" / "mysql-connector-java-5.1.49.jar"
    war = source_tc / "webapps" / "football-portal.war"
    for path in (ear, driver, war, source_wf / "configuration" / "standalone.xml", source_tc / "conf" / "server.xml"):
        if not path.is_file():
            raise RuntimeError("required development deployment/configuration is absent: " + str(path))
    copy_configuration(source_wf / "configuration", wf / "configuration")
    copy_configuration(source_tc / "conf", tc / "conf")
    for base, folders in ((wf, ("deployments", "log", "data", "tmp")), (tc, ("logs", "temp", "work", "webapps"))):
        for folder in folders:
            (base / folder).mkdir(parents=True, exist_ok=True)
    xml = (wf / "configuration" / "standalone.xml").read_text(encoding="utf-8")
    source_url = "/" + DEV["database"] + "?"
    if xml.count(source_url) != 1 or "TRANSACTION_READ_COMMITTED" not in xml:
        raise RuntimeError("unexpected WildFly datasource configuration; test config not finalized")
    (wf / "configuration" / "standalone.xml").write_text(xml.replace(source_url, "/" + TEST_DB + "?", 1), encoding="utf-8")
    tc_xml = (tc / "conf" / "server.xml").read_text(encoding="utf-8")
    if tc_xml.count('port="8088"') != 1:
        raise RuntimeError("unexpected Tomcat connector configuration")
    (tc / "conf" / "server.xml").write_text(tc_xml.replace('port="8088"', 'port="8098"', 1), encoding="utf-8")
    portal_dev = (LOCAL / "portal.properties").read_text(encoding="ascii")
    if portal_dev.count("provider.url=http-remoting://127.0.0.1:8080") != 1:
        raise RuntimeError("unexpected portal provider URL")
    portal_test = portal_dev.replace("provider.url=http-remoting://127.0.0.1:8080", "provider.url=http-remoting://127.0.0.1:8090", 1)
    uploads = RUNTIME / "uploads-test"
    staging = RUNTIME / "staging-test"
    uploads.mkdir(exist_ok=True)
    staging.mkdir(exist_ok=True)
    def java_property(value):
        return "".join("\\u%04x" % ord(char) if ord(char) > 127 else char.replace("\\", "\\\\") for char in str(value))
    portal_test = "\n".join("uploads=" + java_property(uploads) if line.startswith("uploads=") else line for line in portal_test.splitlines()) + "\n"
    portal_file = LOCAL / "portal-test.properties"
    if portal_file.exists():
        raise RuntimeError("private test portal configuration already exists")
    portal_file.write_text(portal_test, encoding="ascii")
    shutil.copy2(ear, wf / "deployments" / ear.name)
    shutil.copy2(driver, wf / "deployments" / driver.name)
    (wf / "deployments" / (ear.name + ".dodeploy")).write_text("", encoding="ascii")
    (wf / "deployments" / (driver.name + ".dodeploy")).write_text("", encoding="ascii")
    shutil.copy2(war, tc / "webapps" / war.name)
    metadata = {"preparedAt": datetime.now(timezone.utc).isoformat(), "wildflyBase": str(wf), "tomcatBase": str(tc),
                "portalProperties": str(portal_file), "testDatabase": TEST_DB, "uploads": str(uploads), "staging": str(staging),
                "wildflyHttpPort": 8090, "wildflyManagementPort": 10090, "tomcatHttpPort": 8098,
                "deploymentSha256": {"ear": hashlib.sha256(ear.read_bytes()).hexdigest(), "war": hashlib.sha256(war.read_bytes()).hexdigest()},
                "clone": clone}
    (LOCAL / "test-runtime.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return metadata


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--phase", choices=("all", "clone", "files"), default="all")
    args = parser.parse_args()
    option = mysql_client_file()
    try:
        clone = clone_database(option) if args.phase in ("all", "clone") else None
        metadata = stage_runtime(clone) if args.phase in ("all", "files") else None
        if clone and metadata is None and (LOCAL / "test-runtime.json").is_file():
            metadata = json.loads((LOCAL / "test-runtime.json").read_text(encoding="utf-8"))
            metadata["clone"] = clone
            (LOCAL / "test-runtime.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    finally:
        option.unlink(missing_ok=True)
    if clone:
        print("Test schema clone complete: %d tables, %d backup bytes; SHA-256 %s" % (clone["testTables"], clone["bytes"], clone["sha256"]))
    if metadata:
        print("Independent test server files staged: WildFly 8090/10090, Tomcat 8098; no service started")


if __name__ == "__main__":
    main()
