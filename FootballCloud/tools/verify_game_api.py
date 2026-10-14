"""End-to-end checks for the published FC26 API and isolated QA identity review.

Run from the FootballCloud directory with ``python tools/verify_game_api.py``.
Only a unique ``qa-`` mapping version is written; the candidate is revoked or
rejected in a finally block. Credentials are read by tools.http_client.Client.
"""

import argparse
import csv
import io
import json
import uuid
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import quote

from http_client import Client, ROOT


DEFAULT_ZIP = ROOT.parent / "球员球队联赛资源数据" / "FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip"
REPORT = ROOT / "audit" / "integration" / "game-api.json"
GAME_ID = "GAME:FC26:PLAYER:206585"
REAL_ID = "REAL:PL:PLAYER:109745"


def source_row(archive):
    with zipfile.ZipFile(archive) as bundle:
        names = [name for name in bundle.namelist() if name.endswith("/pl_players_full_from_save.csv")]
        assert len(names) == 1, "expected exactly one G1 player CSV"
        with bundle.open(names[0]) as stream:
            rows = csv.DictReader(io.TextIOWrapper(stream, encoding="utf-8-sig", newline=""))
            for row in rows:
                if row.get("playerid") == "206585":
                    return row, names[0]
    raise AssertionError("Kepa 206585 absent from G1 CSV")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--fc-zip", type=Path, default=DEFAULT_ZIP)
    args = parser.parse_args()
    release = json.loads((ROOT / "audit" / "integration" / "initial-publication.json").read_text(encoding="utf-8"))["activeRelease"]
    snapshot = release["gameSnapshotId"]
    qa_version = "qa-" + uuid.uuid4().hex
    report = {"checkedAt": datetime.now(timezone.utc).isoformat(), "baseUrl": Client().base,
              "releaseId": release["releaseId"], "gameSnapshotId": snapshot,
              "qaMappingVersion": qa_version, "sourceArchive": str(args.fc_zip),
              "cases": [], "observations": {}, "cleanup": {}}
    client = Client()

    def check(name, action):
        try:
            detail = action()
            report["cases"].append({"name": name, "status": "PASS", "detail": detail})
            return detail
        except Exception as exc:
            report["cases"].append({"name": name, "status": "FAIL", "detail": str(exc)[:600]})
            return None

    def expect_error(method, path, body, status, code):
        result = client.call(method, path, body, expect=status)
        actual = result.get("error", {}).get("code")
        assert actual == code, "expected error %s, got %s" % (code, actual)
        return {"httpStatus": status, "errorCode": actual}

    try:
        def release_check():
            current = client.call("GET", "/releases/active")["data"]
            assert current["releaseId"] == release["releaseId"]
            assert current["gameSnapshotId"] == snapshot
            return {"releaseId": current["releaseId"], "mappingVersion": current["identityMappingVersion"]}
        check("active published release", release_check)

        def snapshot_check():
            item = next(s for s in client.call("GET", "/game/snapshots")["data"]["items"] if s["snapshotId"] == snapshot)
            assert (item["status"], item["playerCount"], item["teamCount"]) == ("READY", 546, 20)
            assert item["packageHash"].lower() == "15d2d2a92a2976786c3bb11cd668c988ad763da5b096ad9427bef9bde94017ce"
            return {"players": item["playerCount"], "teams": item["teamCount"], "packageHash": item["packageHash"]}
        check("FC26 ready snapshot 546/20", snapshot_check)

        def roster_check():
            ids, teams = set(), set()
            for page in range(1, 7):
                data = client.call("GET", "/game/players?page=%d&pageSize=100&snapshotId=%s" % (page, snapshot))["data"]
                assert data["total"] == 546
                for player in data["items"]:
                    assert player["gamePlayerId"] not in ids
                    ids.add(player["gamePlayerId"])
                    teams.add(player["gameTeamId"])
                    assert player["snapshotId"] == snapshot
            assert len(ids) == 546 and len(teams) == 20
            return {"uniquePlayers": len(ids), "distinctRosterTeams": len(teams)}
        check("paginated player roster and 20 team references", roster_check)

        def dictionary_check():
            definitions = client.call("GET", "/game/attribute-definitions?snapshotId=" + snapshot)["data"]["items"]
            assert len(definitions) == 149
            approved = [d["rawCode"] for d in definitions if d["interpretationStatus"] == "APPROVED"]
            assert len(approved) == 34
            assert next(d for d in definitions if d["rawCode"] == "preferredfoot")["interpretationStatus"] == "PENDING"
            report["observations"]["approvedCodes"] = sorted(approved)
            return {"definitions": len(definitions), "approvedNumeric": len(approved), "pending": 115}
        check("149 definitions, 34 approved", dictionary_check)

        def kepa_check():
            source, source_path = source_row(args.fc_zip)
            attrs = client.call("GET", "/game/players/%s/attributes?snapshotId=%s" % (GAME_ID, snapshot))["data"]
            values = {v["rawCode"]: v for v in attrs["attributes"]}
            assert attrs["name"] == source["player_name"] == "Kepa"
            assert len(source) == len(values) == 149
            for code, raw in source.items():
                value = values[code]
                assert value["rawValue"] == raw, "raw drift in " + code
                assert value["sourcePath"] == source_path
                assert value["sourceRowNumber"] == 2
                if value["interpretationStatus"] == "APPROVED":
                    assert value["numericValue"] == (float(raw) if raw else None), "numeric drift in " + code
                else:
                    assert value["interpretationStatus"] == "PENDING"
                    assert value["numericValue"] is None, "pending field interpreted: " + code
            assert values["preferredfoot"]["rawValue"] == "1"
            assert values["acceleration"]["rawValue"] == "38"
            assert values["overallrating"]["rawValue"] == "79"
            return {"gamePlayerId": GAME_ID, "sourcePath": source_path, "rawFieldsMatched": 149,
                    "approvedNumericMatched": 34, "pendingNull": 115,
                    "selectedRaw": {code: values[code]["rawValue"] for code in ("preferredfoot", "acceleration", "overallrating")}}
        check("Kepa G1 exact raw and numeric fidelity", kepa_check)

        compare_ids = [GAME_ID, "GAME:FC26:PLAYER:138412", "GAME:FC26:PLAYER:163264"]
        def comparison(count):
            body = {"snapshotId": snapshot, "gamePlayerIds": compare_ids[:count], "attributeCodes": ["acceleration", "overallrating"]}
            data = client.call("POST", "/game/player-comparisons", body)["data"]
            assert [p["gamePlayerId"] for p in data["players"]] == compare_ids[:count]
            assert len(data["series"]) == 2
            for series in data["series"]:
                assert [v["gamePlayerId"] for v in series["values"]] == compare_ids[:count]
                assert all(v["numericValue"] is not None for v in series["values"])
            return {"players": count, "series": [s["rawCode"] for s in data["series"]]}
        check("two-player numeric comparison", lambda: comparison(2))
        check("three-player numeric comparison", lambda: comparison(3))
        check("unknown enum comparison rejected", lambda: expect_error("POST", "/game/player-comparisons", {"snapshotId": snapshot, "gamePlayerIds": compare_ids[:2], "attributeCodes": ["preferredfoot"]}, 422, "ATTRIBUTE_UNINTERPRETED"))
        check("unknown enum filter rejected", lambda: expect_error("GET", "/game/players?attributeCode=preferredfoot&minValue=1&snapshotId=" + snapshot, None, 422, "ATTRIBUTE_UNINTERPRETED"))
        check("duplicate compare IDs rejected", lambda: expect_error("POST", "/game/player-comparisons", {"snapshotId": snapshot, "gamePlayerIds": [GAME_ID, GAME_ID]}, 400, "INVALID_INPUT"))
        check("four-person comparison rejected", lambda: expect_error("POST", "/game/player-comparisons", {"snapshotId": snapshot, "gamePlayerIds": compare_ids + ["GAME:FC26:PLAYER:163600"]}, 400, "INVALID_INPUT"))
        check("cross-snapshot comparison rejected", lambda: expect_error("POST", "/game/player-comparisons", {"snapshotId": "qa-nonexistent-snapshot", "gamePlayerIds": compare_ids[:2]}, 422, "DATASET_INVALID"))

        link_path = "/players/%s/game-links?mappingVersion=%s" % (REAL_ID, quote(qa_version))
        def links():
            return client.call("GET", link_path)["data"]["items"]
        check("anonymous match creation denied by CSRF", lambda: expect_error("POST", "/admin/game/identity-matches", {"gamePlayerId": GAME_ID, "realPlayerId": REAL_ID, "mappingVersion": qa_version}, 403, "FORBIDDEN"))
        check("unpublished QA mapping hidden from public API", lambda: expect_error("GET", link_path, None, 422, "DATASET_INVALID"))

        match = None
        def cleanup_match(match_id):
            items = client.call("GET", "/admin/game/identity-matches?status=ALL&mappingVersion=" + quote(qa_version))["data"]["items"]
            current = next((item for item in items if item["id"] == match_id), None)
            if current is None:
                raise AssertionError("QA match absent from admin cleanup queue: %s" % match_id)
            if current["status"] not in ("CANDIDATE", "CONFIRMED"):
                return {"status": current["status"], "action": "none"}
            action = "reject" if current["status"] == "CANDIDATE" else "revoke"
            result = client.call("POST", "/admin/game/identity-matches/%s/%s" % (match_id, action), {"expectedVersion": current["version"], "reason": "qa final cleanup"})["data"]
            assert result["status"] in ("REJECTED", "REVOKED")
            return {"status": result["status"], "action": action}
        try:
            def login_check():
                user = client.login()
                return {"userId": user.get("id"), "role": user.get("role")}
            if check("maintainer login", login_check) is not None:
                check("published mapping version frozen", lambda: expect_error("POST", "/admin/game/identity-matches", {"gamePlayerId": GAME_ID, "realPlayerId": REAL_ID, "mappingVersion": release["identityMappingVersion"], "evidence": "qa frozen version probe"}, 409, "VERSION_CONFLICT"))
                def candidate_check():
                    nonlocal match
                    match = client.call("POST", "/admin/game/identity-matches", {"gamePlayerId": GAME_ID, "realPlayerId": REAL_ID, "mappingVersion": qa_version, "evidence": "qa API lifecycle; FC26 G1 player 206585 and published REAL player 109745"})["data"]
                    assert match["status"] == "CANDIDATE" and match["mappingVersion"] == qa_version
                    assert links() == [], "candidate leaked into game-links"
                    return {"candidateId": match["id"], "status": match["status"], "visibleLinks": 0}
                check("candidate remains unlinked", candidate_check)
                if match:
                    def queue_check():
                        queue = client.call("GET", "/admin/game/identity-matches?status=CANDIDATE&mappingVersion=" + quote(qa_version))["data"]
                        items = queue["items"]
                        found = next(item for item in items if item["id"] == match["id"])
                        assert queue["mappingVersion"] == qa_version
                        assert all(item["mappingVersion"] == qa_version for item in items)
                        assert found["gamePlayerId"] == GAME_ID
                        return {"candidateId": found["id"], "gamePlayerName": found.get("gamePlayerName"), "filteredVersion": qa_version}
                    check("maintainer candidate queue", queue_check)
                    path = "/admin/game/identity-matches/%s" % match["id"]
                    def idempotent_check():
                        duplicate = client.call("POST", "/admin/game/identity-matches", {"gamePlayerId": GAME_ID, "realPlayerId": REAL_ID, "mappingVersion": qa_version, "evidence": "qa duplicate candidate"})["data"]
                        assert duplicate["id"] == match["id"] and duplicate["status"] == "CANDIDATE"
                        return {"sameCandidateId": duplicate["id"]}
                    check("duplicate candidate idempotent", idempotent_check)
                    def confirm_check():
                        nonlocal match
                        match = client.call("POST", path + "/confirm", {"expectedVersion": match["version"], "evidence": "qa manual maintainer confirmation against published REAL player 109745"})["data"]
                        visible = links()
                        assert match["status"] == "CONFIRMED" and len(visible) == 1 and visible[0]["gamePlayerId"] == GAME_ID
                        return {"status": match["status"], "visibleLinks": len(visible)}
                    check("maintainer confirmation creates link", confirm_check)
                    if match["status"] == "CONFIRMED":
                        def conflicting_candidate(label, game_id, real_id):
                            candidate = client.call("POST", "/admin/game/identity-matches", {"gamePlayerId": game_id, "realPlayerId": real_id, "mappingVersion": qa_version, "evidence": "qa conflict probe " + label})["data"]
                            assert candidate["status"] == "CANDIDATE"
                            candidate_path = "/admin/game/identity-matches/%s" % candidate["id"]
                            try:
                                expect_error("POST", candidate_path + "/confirm", {"expectedVersion": candidate["version"], "evidence": "qa conflict probe " + label}, 409, "VERSION_CONFLICT")
                            finally:
                                cleaned = cleanup_match(candidate["id"])
                                assert cleaned["status"] == "REJECTED", "conflict unexpectedly confirmed"
                            return {"candidateId": candidate["id"], "confirmation": "VERSION_CONFLICT", "cleanup": "REJECTED"}
                        check("one GAME player cannot confirm two REAL IDs in one version", lambda: conflicting_candidate("same game", GAME_ID, "REAL:PL:PLAYER:15157"))
                        check("one REAL player cannot confirm two GAME IDs in one version", lambda: conflicting_candidate("same real", "GAME:FC26:PLAYER:138412", REAL_ID))
                        def release_isolation_check():
                            published = client.call("GET", "/game/players/%s/attributes?snapshotId=%s" % (GAME_ID, snapshot))["data"]
                            assert published["matchStatus"] == "UNMATCHED", "QA draft leaked into active release"
                            return {"publishedMappingVersion": release["identityMappingVersion"], "publishedMatchStatus": published["matchStatus"]}
                        check("QA confirmation does not alter published match status", release_isolation_check)
                        check("stale review version rejected", lambda: expect_error("POST", path + "/revoke", {"expectedVersion": match["version"] - 1, "reason": "qa stale version"}, 409, "VERSION_CONFLICT"))
                        def revoke_check():
                            nonlocal match
                            match = client.call("POST", path + "/revoke", {"expectedVersion": match["version"], "reason": "qa lifecycle complete; revoke temporary link"})["data"]
                            visible = links()
                            assert match["status"] == "REVOKED" and visible == []
                            return {"status": match["status"], "visibleLinks": 0}
                        check("revoke removes QA link", revoke_check)
                        report["observations"]["draftMappingLifecycle"] = "The same unpublished qa mappingVersion returned 0 candidate links, 1 confirmed link, then 0 revoked links. Published or scenario-referenced versions must be frozen before consumers pin them."
        finally:
            if match:
                try:
                    report["cleanup"] = cleanup_match(match["id"])
                except Exception as exc:
                    report["cleanup"] = {"status": "FAILED", "detail": str(exc)[:300]}
            else:
                report["cleanup"] = {"status": "no active QA mapping"}
    finally:
        report["result"] = "PASS" if all(c["status"] == "PASS" for c in report["cases"]) and report["cleanup"].get("status") != "FAILED" else "FAIL"
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print("GAME API %s: %d checks; report %s" % (report["result"], len(report["cases"]), REPORT))
    return 0 if report["result"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
