"""Live publication checks. Run failure first; run rollback only in an agreed quiet window.

The failure phase adds isolated QA artifacts/batches and never activates a release.
The rollback phase briefly activates a duplicate manifest, then restores the original.
"""
import argparse
import hashlib
import json
import time
import uuid
from pathlib import Path
from urllib.parse import urlparse

from http_client import Client, ROOT


def record(report, name, ok, detail=None):
    report["checks"].append({"name": name, "pass": bool(ok), "detail": detail})
    if not ok:
        raise AssertionError(name + (": " + str(detail) if detail else ""))


def active(client):
    return client.call("GET", "/releases/active")["data"]


def batch_status(client, batch_id):
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        batch = client.call("GET", "/admin/imports/" + batch_id)["data"]
        if batch["status"] not in ("VALIDATING", "IMPORTING"):
            return batch
        time.sleep(1)
    raise TimeoutError("QA import did not finish: " + batch_id)


def failure_phase(client, report):
    config = json.loads((ROOT / ".local" / "runtime.json").read_text(encoding="utf-8"))
    upload_dir = Path(config["uploads"]).resolve()
    if not upload_dir.is_dir() or ROOT.resolve() not in upload_dir.parents:
        raise RuntimeError("Configured upload directory is not inside this project")
    upload_id = str(uuid.uuid4())
    fixture = upload_dir / (upload_id + ".zip")
    payload = b"QA invalid ZIP: intentionally no local file headers\n"
    with fixture.open("xb") as stream:
        stream.write(payload)
    report["fixture"] = {"uploadId": upload_id, "sha256": hashlib.sha256(payload).hexdigest()}
    before = active(client)
    artifact = client.call("POST", "/admin/artifacts", {"type": "REAL", "uploadId": upload_id})["data"]
    record(report, "artifact_hash", artifact["packageHash"] == report["fixture"]["sha256"])
    first = client.call("POST", "/admin/imports", {"artifactId": artifact["id"]})["data"]
    first = batch_status(client, first["id"])
    record(report, "invalid_zip_failed", first["status"] == "FAILED", first["status"])
    record(report, "invalid_zip_unpublished", client.call("GET", "/matches?realPublicationId=" + first["dataVersion"], expect=422)["error"]["code"] == "DATASET_INVALID")
    duplicate = client.call("POST", "/admin/imports", {"artifactId": artifact["id"]})["data"]
    record(report, "duplicate_import_idempotent", duplicate["id"] == first["id"] and duplicate["dataVersion"] == first["dataVersion"])
    reprocessed = client.call("POST", "/admin/imports", {"artifactId": artifact["id"], "reprocess": True})["data"]
    reprocessed = batch_status(client, reprocessed["id"])
    record(report, "reprocess_new_batch_and_version", reprocessed["id"] != first["id"] and reprocessed["dataVersion"] != first["dataVersion"])
    record(report, "reprocess_failed_unpublished", reprocessed["status"] == "FAILED" and client.call("GET", "/matches?realPublicationId=" + reprocessed["dataVersion"], expect=422)["error"]["code"] == "DATASET_INVALID")
    record(report, "failure_active_unchanged", active(client)["releaseId"] == before["releaseId"])
    report["failure"] = {"artifactId": artifact["id"], "firstBatchId": first["id"], "secondBatchId": reprocessed["id"], "activeReleaseId": before["releaseId"]}


def digest(value):
    return hashlib.sha256(json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")).hexdigest()


def personal_snapshot(client):
    paths = ("/me/favorites", "/me/lineups", "/scenarios")
    return {path: digest(client.call("GET", path)["data"]) for path in paths}


def activate(client, release_id, expected_version):
    return client.call("POST", "/admin/releases/" + release_id + "/activate", {"expectedVersion": expected_version, "idempotencyKey": str(uuid.uuid4())})["data"]


def rollback_phase(client, report):
    original = active(client)
    if not original.get("releaseId"):
        raise RuntimeError("Isolated service needs an active release before rollback QA")
    baseline = personal_snapshot(client)
    body = {key: original[key] for key in ("realPublicationId", "catalogPublicationId", "gameSnapshotId", "identityMappingVersion")}
    duplicate = client.call("POST", "/admin/releases", body)["data"]
    report["rollback"] = {"originalReleaseId": original["releaseId"], "temporaryReleaseId": duplicate["releaseId"]}
    try:
        changed = activate(client, duplicate["releaseId"], original["version"])
        record(report, "temporary_release_active", changed["releaseId"] == duplicate["releaseId"])
        for key in body:
            record(report, "temporary_release_same_" + key, changed.get(key) == body[key])
    finally:
        now = active(client)
        if now["releaseId"] == duplicate["releaseId"]:
            activate(client, original["releaseId"], now["version"])
    restored = active(client)
    record(report, "rollback_restored_original", restored["releaseId"] == original["releaseId"])
    record(report, "rollback_personal_and_simulation_unchanged", personal_snapshot(client) == baseline)
    report["rollback"]["restoredVersion"] = restored["version"]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("phase", choices=("failure", "rollback"), help="rollback changes active release briefly; coordinate its execution")
    parser.add_argument("--base-url", default="http://127.0.0.1:8088/football-portal/api/v1")
    parser.add_argument("--password-file", type=Path, help="Optional local administrator password file; never recorded in reports")
    args = parser.parse_args()
    api_port = urlparse(args.base_url).port
    if args.phase == "rollback" and api_port == 8088:
        raise RuntimeError("Rollback QA must use the isolated test service, not the live development service")
    config_file = ROOT / ".local" / ("test-runtime.json" if api_port == 8098 else "runtime.json")
    config = json.loads(config_file.read_text(encoding="utf-8"))
    database = config["testDatabase" if api_port == 8098 else "database"]
    report = {"phase": args.phase, "apiBase": args.base_url.rstrip("/"), "database": database, "command": "python tools/verify_publication.py " + args.phase + " --base-url " + args.base_url, "timestampUtc": __import__("datetime").datetime.now(__import__("datetime").timezone.utc).isoformat(), "checks": []}
    client = Client()
    client.base = args.base_url.rstrip("/")
    client.login(password=args.password_file.read_text(encoding="utf-8").strip() if args.password_file else None)
    output = ROOT / "audit" / "integration" / ("publication-api.json" if args.phase == "failure" else "publication-rollback.json")
    try:
        (failure_phase if args.phase == "failure" else rollback_phase)(client, report)
        report["exitCode"] = 0
    except Exception:
        report["exitCode"] = 1
        raise
    finally:
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"phase": args.phase, "checks": len(report["checks"]), "passed": all(x["pass"] for x in report["checks"]), "report": str(output)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
