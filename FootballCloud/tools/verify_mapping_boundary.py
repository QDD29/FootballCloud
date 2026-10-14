"""Read-only mapping version boundary checks against the isolated acceptance API.

The only POST deliberately fails in the request gate before scenario creation.
No identity match, release, publication, or scenario is written.
"""
import argparse
import json
import uuid
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import quote, urlparse

from http_client import Client, ROOT


GAME_ID = "GAME:FC26:PLAYER:206585"
REAL_ID = "REAL:PL:PLAYER:109745"
REPORT = ROOT / "audit" / "integration" / "mapping-boundary.json"


def check(report, name, response, status, code=None):
    actual = response.get("error", {}).get("code")
    passed = response["_status"] == status and (code is None or actual == code)
    report["checks"].append({"name": name, "pass": passed, "httpStatus": response["_status"], "errorCode": actual})
    if not passed:
        raise AssertionError(name + ": expected " + str((status, code)) + ", got " + str((response["_status"], actual)))


def raw_call(client, method, path, body=None):
    import urllib.error
    import urllib.request
    payload = None if body is None else json.dumps(body).encode("utf-8")
    headers = {"Content-Type": "application/json"}
    if client.csrf:
        headers["X-CSRF-Token"] = client.csrf
    request = urllib.request.Request(client.base + path, data=payload, headers=headers, method=method)
    try:
        with client.opener.open(request, timeout=30) as response:
            result = json.load(response)
            result["_status"] = response.status
    except urllib.error.HTTPError as error:
        result = json.load(error)
        result["_status"] = error.code
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://127.0.0.1:8098/football-portal/api/v1")
    args = parser.parse_args()
    if urlparse(args.base_url).port != 8098:
        raise RuntimeError("Boundary QA is restricted to the isolated acceptance service on port 8098")
    config = json.loads((ROOT / ".local" / "test-runtime.json").read_text(encoding="utf-8"))
    report = {"schemaVersion": "mapping-boundary-http-v1", "checkedAt": datetime.now(timezone.utc).isoformat(),
              "apiBase": args.base_url, "database": config["testDatabase"], "checks": [], "command": "python tools/verify_mapping_boundary.py --base-url " + args.base_url}
    anonymous = Client(); anonymous.base = args.base_url.rstrip("/")
    admin = Client(); admin.base = anonymous.base; admin.login()
    active = anonymous.call("GET", "/releases/active")["data"]
    historical = json.loads((ROOT / "audit" / "integration" / "publication-rollback.json").read_text(encoding="utf-8"))["rollback"]["temporaryReleaseId"]
    draft = "qa-boundary-" + uuid.uuid4().hex
    report["activeReleaseId"] = active["releaseId"]
    report["historicalReleaseId"] = historical
    report["draftProbeVersion"] = draft
    base = "/players/" + REAL_ID + "/game-links"
    try:
        default = raw_call(anonymous, "GET", base)
        check(report, "anonymous_uses_active_published_mapping", default, 200)
        if default["data"]["mappingVersion"] != active["identityMappingVersion"]:
            raise AssertionError("Default mapping differs from active release")
        old = raw_call(anonymous, "GET", base + "?releaseId=" + quote(historical))
        check(report, "anonymous_historical_release_readable", old, 200)
        if old["data"]["mappingVersion"] != active["identityMappingVersion"]:
            raise AssertionError("Historical release mapping unexpected")
        for alias in ("mappingVersion", "identityMappingVersion"):
            rejected = raw_call(anonymous, "GET", base + "?" + alias + "=" + quote(draft))
            check(report, "anonymous_draft_" + alias + "_rejected", rejected, 422, "DATASET_INVALID")
        game_rejected = raw_call(anonymous, "GET", "/game/players/" + GAME_ID + "/attributes?mappingVersion=" + quote(draft))
        check(report, "anonymous_game_status_draft_rejected", game_rejected, 422, "DATASET_INVALID")
        conflicting = raw_call(anonymous, "GET", base + "?mappingVersion=" + quote(active["identityMappingVersion"]) + "&identityMappingVersion=" + quote(draft))
        check(report, "conflicting_aliases_rejected", conflicting, 400, "INVALID_INPUT")
        preview = raw_call(admin, "GET", base + "?mappingVersion=" + quote(draft))
        check(report, "maintainer_draft_preview_allowed", preview, 200)
        if preview["data"]["mappingVersion"] != draft:
            raise AssertionError("Maintainer preview mapping differs from requested draft")
        scenario = raw_call(admin, "POST", "/scenarios?identityMappingVersion=" + quote(draft), {})
        check(report, "scenario_creation_rejects_draft_even_for_admin", scenario, 422, "DATASET_INVALID")
        final = anonymous.call("GET", "/releases/active")["data"]
        if final["releaseId"] != active["releaseId"] or final["version"] != active["version"]:
            raise AssertionError("Active release changed during read-only boundary QA")
        report["checks"].append({"name": "active_release_unchanged", "pass": True, "releaseId": final["releaseId"]})
        report["exitCode"] = 0
    except Exception:
        report["exitCode"] = 1
        raise
    finally:
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"checks": len(report["checks"]), "passed": all(item["pass"] for item in report["checks"]), "report": str(REPORT)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
