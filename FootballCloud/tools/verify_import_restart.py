"""Two-stage single-node restart QA: prepare one synthetic IMPORTING batch, then check.

Run `prepare` immediately before the controlled deployment and `check` afterward.
Only a new QA row is inserted; the existing artifacts, imports, and release are untouched.
"""
import argparse
import hashlib
import json
import time
import uuid

from database import ROOT, cfg, run
from http_client import Client


STATE = ROOT / "audit" / "integration" / "import-restart-qa.json"
DB = cfg["database"]


def sql_text(value):
    if not isinstance(value, str) or not value.replace("-", "").replace("_", "").isalnum():
        raise ValueError("Unsafe QA SQL value")
    return "'" + value + "'"


def rows(query):
    lines = run(query, database=DB).strip().splitlines()
    return [dict(zip(lines[0].split("\t"), line.split("\t"))) for line in lines[1:]] if lines else []


def active_release():
    return Client().call("GET", "/releases/active")["data"]["releaseId"]


def prepare():
    if STATE.exists():
        previous = json.loads(STATE.read_text(encoding="utf-8"))
        if previous.get("phase") != "checked":
            raise RuntimeError("Existing restart QA is pending; inspect it before preparing another")
    source = rows("SELECT artifactId FROM meta_import_batch WHERE status='PUBLISHED' AND type='REAL' ORDER BY createdAt DESC LIMIT 1;")
    if len(source) != 1:
        raise RuntimeError("A published REAL artifact is required for the isolated QA row")
    marker = str(uuid.uuid4())
    batch_id = "batch-qa-restart-" + marker
    data_version = "real-qa-restart-" + marker
    import_key = hashlib.sha256(("QA_RESTART|" + marker).encode("ascii")).hexdigest()
    active = active_release()
    sql = "INSERT INTO meta_import_batch (id,importKey,artifactId,type,status,dataVersion,parserVersion,ruleVersion,countsJson,errorMessage,createdAt,finishedAt,version) VALUES (" + ",".join((sql_text(batch_id), sql_text(import_key), sql_text(source[0]["artifactId"]), "'REAL'", "'IMPORTING'", sql_text(data_version), "'QA_RESTART'", "'QA_RESTART'", "NULL", "NULL", str(int(time.time() * 1000)), "NULL", "0")) + ");"
    run(sql, database=DB)
    state = {"phase": "prepared", "batchId": batch_id, "dataVersion": data_version, "originalReleaseId": active, "checks": [{"name": "isolated_qa_row_inserted", "pass": True}]}
    STATE.parent.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"phase": "prepared", "batchId": batch_id, "activeReleaseId": active}, ensure_ascii=False))


def check():
    state = json.loads(STATE.read_text(encoding="utf-8"))
    if state["phase"] not in ("prepared", "checked"):
        raise RuntimeError("No prepared restart QA row")
    found = rows("SELECT id,status,errorMessage,finishedAt,version FROM meta_import_batch WHERE id=" + sql_text(state["batchId"]) + ";")
    if len(found) != 1:
        raise AssertionError("QA batch missing")
    batch = found[0]
    checks = [
        {"name": "interrupted_marked_failed", "pass": batch["status"] == "FAILED"},
        {"name": "recovery_message", "pass": "reprocess=true" in batch["errorMessage"]},
        {"name": "recovery_finished_and_versioned", "pass": batch["finishedAt"] != "NULL" and int(batch["version"]) == 1},
        {"name": "active_release_unchanged", "pass": active_release() == state["originalReleaseId"]},
        {"name": "unpublished_version_rejected", "pass": Client().call("GET", "/matches?realPublicationId=" + state["dataVersion"], expect=422)["error"]["code"] == "DATASET_INVALID"},
    ]
    state["checks"] = state["checks"][:1] + checks
    state["phase"] = "checked" if all(item["pass"] for item in checks) else "check_failed"
    STATE.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
    if state["phase"] != "checked":
        raise AssertionError("Restart recovery failed: " + json.dumps(checks, ensure_ascii=False))
    print(json.dumps({"phase": "checked", "batchId": state["batchId"], "checks": len(checks)}, ensure_ascii=False))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("phase", choices=("prepare", "check"))
    args = parser.parse_args()
    (prepare if args.phase == "prepare" else check)()
