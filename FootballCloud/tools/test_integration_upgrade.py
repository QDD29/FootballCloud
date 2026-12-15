# 用途：用隔离 MySQL 验证空库、主线库和旧同步库迁移。
"""在独立的 MySQL 5.7 实例验证空库、主线及旧同步库迁移。"""
import argparse
import hashlib
import json
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import tempfile
import time

PROJECT = Path(__file__).resolve().parents[1]
MIGRATIONS = PROJECT / "football-persistence/src/main/resources/db/migration"
LEGACY = "V017__football_sync.sql"
CURRENT = "V019__football_sync.sql"
CLUBS = "V020__club_scouting.sql"


def verify(mysql_home):
    def available_port():
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", 0))
            return listener.getsockname()[1]

    port = available_port()
    user = "football_verify"
    password = secrets.token_hex(20)
    mysql = mysql_home / "bin/mysql.exe"
    mysqld = mysql_home / "bin/mysqld.exe"
    with tempfile.TemporaryDirectory(prefix="football-migration-") as directory:
        folder = Path(directory)
        data = folder / "mysql"
        fixture = folder / "fixture"
        fixture_migrations = fixture / MIGRATIONS.relative_to(PROJECT)
        fixture_migrations.mkdir(parents=True)
        (fixture / ".local").mkdir()
        (fixture / "tools").mkdir()
        shutil.copy2(PROJECT / "tools/database.py", fixture / "tools/database.py")
        for script in MIGRATIONS.glob("V*.sql"):
            shutil.copy2(script, fixture_migrations / script.name)
        server_command = [str(mysqld), "--no-defaults", "--basedir=" + str(mysql_home),
                          "--datadir=" + str(data)]
        subprocess.run(server_command + ["--initialize-insecure"], check=True, timeout=90,
                       capture_output=True)
        client = [str(mysql), "--no-defaults", "--protocol=TCP", "--host=127.0.0.1",
                  f"--port={port}", "--user=root", "--skip-password", "--batch", "--skip-column-names",
                  "--default-character-set=utf8mb4"]

        def query(sql, schema=None):
            result = subprocess.run(client + ([schema] if schema else []), input=sql,
                                    encoding="utf-8", capture_output=True, timeout=30)
            if result.returncode:
                raise RuntimeError(result.stderr.strip())
            return result.stdout.strip()

        def apply(schema, name, succeeds=True):
            config = {"mysqlHome": str(mysql_home), "mysqlPort": port, "database": schema,
                      "dbUser": user, "dbPassword": password}
            (fixture / ".local/runtime.json").write_text(json.dumps(config), encoding="utf-8")
            result = subprocess.run([sys.executable, "-X", "utf8", str(fixture / "tools/database.py"), "migrate",
                                     "--sql-file", str(fixture_migrations / name)], encoding="utf-8",
                                    capture_output=True, timeout=45)
            if (result.returncode == 0) != succeeds:
                raise AssertionError(result.stdout + result.stderr)
            return result.stdout + result.stderr

        def bootstrap(schema, through, existing):
            query(f"CREATE DATABASE {schema} CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
                  f"GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON {schema}.*"
                  f" TO '{user}'@'127.0.0.1';")
            if existing:
                statements = []
                for entry in sorted(fixture_migrations.glob("V*.sql"))[:through]:
                    statements.append(entry.read_text(encoding="utf-8"))
                    checksum = hashlib.sha256(entry.read_bytes()).hexdigest()
                    if int(entry.name[1:4]) < 11:
                        continue
                    statements.append(f"INSERT INTO meta_schema_migration(filename,checksum,appliedAt) "
                                      f"VALUES ('{entry.name}','{checksum}',123);")
                query("\n".join(statements), schema)
            else:
                for entry in sorted(fixture_migrations.glob("V*.sql"))[:through]:
                    apply(schema, entry.name)

        def account_ledger(schema):
            version = query("SELECT COUNT(*) FROM meta_schema_migration "
                            "WHERE filename LIKE 'V0%';", schema)
            return int(version)

        flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
        with (folder / "mysql.log").open("wb") as log:
            server = subprocess.Popen(server_command + [f"--port={port}", "--bind-address=127.0.0.1",
                                                        "--explicit-defaults-for-timestamp=ON"],
                                      stdout=log, stderr=subprocess.STDOUT, creationflags=flags)
            try:
                deadline = time.monotonic() + 45
                while True:
                    try:
                        query("SELECT 1;")
                        break
                    except RuntimeError:
                        if time.monotonic() > deadline or server.poll() is not None:
                            raise RuntimeError("独立 MySQL 实例未能启动")
                        time.sleep(0.5)
                query(f"CREATE USER '{user}'@'127.0.0.1' IDENTIFIED BY '{password}';")

                bootstrap("fc_empty", 20, False)
                assert account_ledger("fc_empty") == 20
                assert "Already applied" in apply("fc_empty", CURRENT)
                assert "Already applied" in apply("fc_empty", CLUBS)
                print("空库 20 份迁移和重复执行通过", flush=True)

                bootstrap("fc_main", 18, True)
                apply("fc_main", CURRENT)
                apply("fc_main", CLUBS)
                assert query("SELECT COUNT(*) FROM club_organization", "fc_main") == "0"
                assert query("SELECT COUNT(*) FROM club_recommendation", "fc_main") == "0"
                assert query("SELECT COUNT(*) FROM sim_injury", "fc_main") == "0"
                assert query("SELECT COUNT(*) FROM meta_sync_settings", "fc_main") == "1"
                print("已有主线库升级通过", flush=True)

                bootstrap("fc_legacy", 16, True)
                shutil.copy2(fixture_migrations / CURRENT, fixture_migrations / LEGACY)
                apply("fc_legacy", LEGACY)
                (fixture_migrations / LEGACY).unlink()
                query("UPDATE meta_sync_settings SET times='09:30',version=654 WHERE id='football';"
                      "INSERT INTO meta_sync_run (id,status,startedAt,finishedAt,publishAt,completedPlayers,"
                      "totalPlayers,held,version) VALUES ('fixture','READY',123,124,125,9,9,1,0);",
                      "fc_legacy")
                apply("fc_legacy", "V017__player_injury.sql")
                apply("fc_legacy", "V018__injury_personal_scope.sql")
                assert "Verified existing" in apply("fc_legacy", CURRENT)
                assert "Already applied" in apply("fc_legacy", CURRENT)
                assert query("SELECT times,version FROM meta_sync_settings", "fc_legacy") == "09:30\t654"
                assert query("SELECT status FROM meta_sync_run WHERE id='fixture'", "fc_legacy") == "READY"
                assert query("SELECT COUNT(DISTINCT appliedAt),COUNT(*) FROM meta_schema_migration "
                             f"WHERE filename IN ('{LEGACY}','{CURRENT}')", "fc_legacy") == "1\t2"
                print("旧同步库升级、数据保留与重复执行通过", flush=True)

                query(f"CREATE DATABASE fc_partial; GRANT SELECT,INSERT,CREATE ON fc_partial.*"
                      f" TO '{user}'@'127.0.0.1';")
                query("CREATE TABLE meta_sync_run (id INT PRIMARY KEY);", "fc_partial")
                assert "旧同步迁移" in apply("fc_partial", CURRENT, succeeds=False)
                print("缺失账本的半迁移库拒绝登记通过", flush=True)
            finally:
                # On Windows MySQL 8 can spawn a child that retains the data files.
                if server.poll() is None:
                    try:
                        if Path(query("SELECT @@datadir")).samefile(data):
                            query("SHUTDOWN")
                            server.wait(timeout=20)
                    finally:
                        if server.poll() is None:
                            server.terminate()
                            server.wait(timeout=20)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mysql-home", required=True, type=Path)
    verify(parser.parse_args().mysql_home.resolve())
