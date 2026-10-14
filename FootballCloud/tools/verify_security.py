"""Isolated live security and user-boundary acceptance checks on port 8098.

Creates only qa_* users, workspace memberships, favorites, lineups, and a
scenario in the acceptance database. No production/development API is used.
"""

import concurrent.futures
import json
import secrets
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timezone

from http_client import Client, ROOT


REPORT = ROOT / "audit" / "integration" / "security-api.json"
INITIAL_PASSWORD = secrets.token_urlsafe(22)
CHANGED_PASSWORD = secrets.token_urlsafe(22)


def main():
    admin = Client()
    if not admin.base.startswith("http://127.0.0.1:8098/"):
        raise RuntimeError("security acceptance is restricted to the isolated 8098 test API")
    report = {"startedAt": datetime.now(timezone.utc).isoformat(), "baseUrl": admin.base, "cases": [], "qa": {}}

    def case(name, action, nonfatal=False):
        try:
            detail = action()
            report["cases"].append({"name": name, "status": "PASS", "detail": detail})
            return detail
        except Exception as exc:
            report["cases"].append({"name": name, "status": "FAIL", "detail": str(exc)[:500]})
            if not nonfatal:
                raise
            return None

    def data(client, method, path, body=None):
        return client.call(method, path, body)["data"]

    def reject(client, method, path, body, status, code):
        result = client.call(method, path, body, expect=status)
        actual = result.get("error", {}).get("code")
        assert actual == code, "expected %s, got %s" % (code, actual)
        return {"httpStatus": status, "errorCode": actual}

    def wrong_origin(client):
        body = json.dumps({"type": "GAME_PLAYER", "subjectId": "GAME:FC26:PLAYER:206585"}).encode("utf-8")
        request = urllib.request.Request(client.base + "/me/favorites", data=body, method="POST",
                                         headers={"Content-Type": "application/json", "Origin": "https://qa-origin-mismatch.invalid",
                                                  "X-CSRF-Token": client.csrf})
        try:
            with client.opener.open(request, timeout=15) as response:
                status, result = response.status, json.load(response)
        except urllib.error.HTTPError as error:
            status, result = error.code, json.load(error)
        assert status == 403 and result["error"]["code"] == "FORBIDDEN"
        return {"httpStatus": status, "errorCode": result["error"]["code"]}

    def malformed_json(client, raw):
        request = urllib.request.Request(client.base + "/me/favorites", data=raw.encode("utf-8"), method="POST",
                                         headers={"Content-Type": "application/json", "X-CSRF-Token": client.csrf})
        try:
            with client.opener.open(request, timeout=15) as response:
                status, result = response.status, json.load(response)
        except urllib.error.HTTPError as error:
            status, result = error.code, json.load(error)
        actual = result.get("error", {}).get("code")
        assert status == 400 and actual == "INVALID_INPUT", "expected 400 INVALID_INPUT, got %s %s" % (status, actual)
        return {"httpStatus": status, "errorCode": actual}

    try:
        case("isolated acceptance API and admin login", lambda: {"releaseId": data(admin, "GET", "/releases/active")["releaseId"], "adminRole": admin.login()["role"]})
        tag = str(int(time.time())) + "_" + uuid.uuid4().hex[:6]
        users = {}
        for label in ("owner", "member", "disabled"):
            name = "qa_" + label + "_" + tag
            account = data(admin, "POST", "/admin/users", {"username": name, "password": INITIAL_PASSWORD, "role": "USER"})
            client = Client()
            client.login(name, INITIAL_PASSWORD)
            data(client, "POST", "/me/password", {"currentPassword": INITIAL_PASSWORD, "newPassword": CHANGED_PASSWORD})
            reject(client, "GET", "/me", None, 401, "UNAUTHENTICATED")
            client.login(name, CHANGED_PASSWORD)
            users[label] = {"name": name, "account": account, "client": client}
            report["qa"][label] = {"username": name, "userId": account["id"], "workspaceId": account["workspaceId"]}
        owner, member, disabled = (users[key]["client"] for key in ("owner", "member", "disabled"))
        owner_ws = users["owner"]["account"]["workspaceId"]
        case("initial password change revokes prior session", lambda: {"qaUsers": 3, "roles": [data(c, "GET", "/me")["role"] for c in (owner, member, disabled)]})

        case("mismatched Origin blocks authenticated write", lambda: wrong_origin(owner))
        def no_csrf():
            old = owner.csrf
            try:
                owner.csrf = None
                return reject(owner, "POST", "/me/favorites", {"type": "GAME_PLAYER", "subjectId": "GAME:FC26:PLAYER:206585"}, 403, "FORBIDDEN")
            finally:
                owner.csrf = old
        case("missing CSRF blocks cookie write", no_csrf)
        def role_tamper():
            attempted = reject(owner, "POST", "/admin/users", {"username": "qa_injected_" + tag, "password": INITIAL_PASSWORD,
                                                                "role": "ADMIN", "actor": {"id": users["owner"]["account"]["id"], "role": "ADMIN"}}, 403, "FORBIDDEN")
            assert data(owner, "GET", "/me")["role"] == "USER"
            return attempted
        case("body actor and role cannot elevate USER", role_tamper)
        case("JSON null body rejected", lambda: malformed_json(owner, "null"), nonfatal=True)
        case("JSON array body rejected", lambda: malformed_json(owner, "[]"), nonfatal=True)
        case("JSON duplicate field rejected", lambda: malformed_json(owner, '{"type":"GAME_PLAYER","type":"PLAYER","subjectId":"GAME:FC26:PLAYER:206585"}'), nonfatal=True)

        def concurrent_favorite():
            clients = []
            for _ in range(4):
                client = Client()
                client.login(users["owner"]["name"], CHANGED_PASSWORD)
                clients.append(client)
            import threading
            barrier = threading.Barrier(len(clients))
            def add(client):
                barrier.wait(timeout=10)
                return data(client, "POST", "/me/favorites", {"type": "GAME_PLAYER", "subjectId": "GAME:FC26:PLAYER:206585"})
            with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
                results = list(pool.map(add, clients))
            ids = {item["id"] for item in results}
            favorites = data(owner, "GET", "/me/favorites")
            matching = [item for item in favorites if item["type"] == "GAME_PLAYER" and item["subjectId"] == "GAME:FC26:PLAYER:206585"]
            assert len(ids) == len(matching) == 1 and matching[0]["id"] in ids
            return {"concurrentRequests": 4, "distinctReturnedIds": len(ids), "persistedRows": len(matching)}
        case("concurrent same-user favorite is one row", concurrent_favorite)

        release = data(owner, "GET", "/releases/active")
        real_players = data(owner, "GET", "/players?pageSize=20")
        assert len(real_players) >= 11
        slots = [{"slot": "S%d" % (i + 1), "playerId": player["id"], "starter": True} for i, player in enumerate(real_players[:11])]
        real_body = {"workspaceId": owner_ws, "name": "qa real plan " + tag, "contextType": "REAL",
                     "contextId": release["catalogPublicationId"], "formation": "4-2-3-1", "slots": slots}
        plan = data(owner, "POST", "/me/lineups", real_body)
        report["qa"]["ownerLineupId"] = plan["id"]
        def version_conflict():
            revised = dict(real_body, name="qa revised plan " + tag, expectedVersion=plan["version"])
            updated = data(owner, "PUT", "/me/lineups/" + plan["id"], revised)
            assert updated["version"] > plan["version"]
            return reject(owner, "PUT", "/me/lineups/" + plan["id"], revised, 409, "VERSION_CONFLICT")
        case("lineup stale expectedVersion rejected", version_conflict)
        def duplicate_slot():
            invalid = dict(real_body, slots=slots[:-1] + [{"slot": "S1", "playerId": real_players[11]["id"], "starter": True}])
            return reject(owner, "POST", "/me/lineups", invalid, 400, "INVALID_INPUT")
        case("lineup duplicate starter slot rejected", duplicate_slot)

        membership = data(owner, "POST", "/workspaces/" + owner_ws + "/members", {"userId": users["member"]["account"]["id"]})
        member_body = dict(real_body, name="qa member plan " + tag)
        member_plan = data(member, "POST", "/me/lineups", member_body)
        report["qa"]["memberLineupId"] = member_plan["id"]
        def revoked_workspace():
            updated = data(owner, "POST", "/workspaces/" + owner_ws + "/members", {"userId": users["member"]["account"]["id"], "active": False, "expectedVersion": membership["version"]})
            assert updated["active"] is False
            path = "/me/lineups/" + member_plan["id"]
            checks = [reject(member, "GET", path, None, 403, "FORBIDDEN"),
                      reject(member, "PUT", path, dict(member_body, expectedVersion=member_plan["version"]), 403, "FORBIDDEN"),
                      reject(member, "POST", path + "/copy", {"name": "qa denied copy " + tag}, 403, "FORBIDDEN")]
            return {"membershipActive": False, "detailWriteCopyHttpStatuses": [c["httpStatus"] for c in checks]}
        case("workspace revocation blocks lineup GET PUT copy", revoked_workspace)
        def revoked_list():
            items = data(member, "GET", "/me/lineups")
            assert all(item["id"] != member_plan["id"] for item in items)
            return {"httpStatus": 200, "revokedLineupHidden": True}
        case("revoked workspace lineup filtered from list", revoked_list, nonfatal=True)

        def disabled_session():
            current = next(item for item in data(admin, "GET", "/admin/users") if item["id"] == users["disabled"]["account"]["id"])
            changed = data(admin, "PUT", "/admin/users/" + current["id"], {"active": False, "expectedVersion": current["version"]})
            assert changed["active"] is False
            old = reject(disabled, "GET", "/me", None, 401, "UNAUTHENTICATED")
            fresh = Client()
            login = reject(fresh, "POST", "/session", {"username": users["disabled"]["name"], "password": CHANGED_PASSWORD}, 401, "UNAUTHENTICATED")
            return {"oldSession": old["httpStatus"], "newLogin": login["httpStatus"]}
        case("disabled account immediately loses session and login", disabled_session)

        def simulation_lineup_after_transfer():
            scenario = data(owner, "POST", "/scenarios", {"workspaceId": owner_ws, "name": "qa security scenario " + tag,
                                                          "initialTime": "2026-07-01T00:00:00Z", "confirmInitialMembership": True,
                                                          "manageAllClubs": True})
            report["qa"]["scenarioId"] = scenario["id"]
            root = "/scenarios/" + scenario["id"]
            clubs = data(owner, "GET", root + "/clubs")
            club, roster = None, None
            for candidate in clubs:
                result = owner.call("GET", root + "/market?clubId=" + candidate["id"] + "&pageSize=100")
                eligible = [p for p in result["data"] if p["playingClub"] == candidate["id"] and p["owningClub"] == candidate["id"]]
                if len(eligible) >= 11:
                    club, roster = candidate, eligible
                    break
            assert club is not None, "no scenario club has 11 eligible players"
            other = next(item for item in clubs if item["id"] != club["id"])
            sim_slots = [{"slot": "S%d" % (i + 1), "playerId": p["id"], "starter": True} for i, p in enumerate(roster[:11])]
            sim_body = {"workspaceId": owner_ws, "name": "qa retained SIM plan " + tag, "contextType": "SIMULATION",
                        "contextId": scenario["id"], "actingClub": club["id"], "formation": "4-2-3-1", "slots": sim_slots}
            sim_plan = data(owner, "POST", "/me/lineups", sim_body)
            report["qa"]["simLineupId"] = sim_plan["id"]
            selected = roster[0]
            offer = data(owner, "POST", root + "/offers", {"actingClub": other["id"], "playerId": selected["id"],
                                                                    "fromClub": club["id"], "toClub": other["id"], "type": "PERMANENT",
                                                                    "fee": "1000.25", "currency": "GBP", "expiresAt": "2026-08-01T00:00:00Z"})
            for action, acting in (("submit", other["id"]), ("accept", club["id"]), ("complete", other["id"])):
                result = data(owner, "POST", "/offers/" + offer["id"] + "/" + action,
                              {"actingClub": acting, "expectedVersion": offer["version"], "idempotencyKey": uuid.uuid4().hex})
                offer = result["offer"]
            retained = data(owner, "GET", "/me/lineups/" + sim_plan["id"])
            assert retained["slots"] == sim_slots
            assert any(selected["id"] in warning for warning in retained["warnings"])
            return {"scenarioId": scenario["id"], "lineupId": sim_plan["id"], "transferredPlayerId": selected["id"],
                    "retainedSlots": len(retained["slots"]), "warnings": len(retained["warnings"])}
        case("old SIM lineup retained with out-of-club warning", simulation_lineup_after_transfer)
    except Exception as failure:
        report["failure"] = str(failure)[:500]
    finally:
        report["finishedAt"] = datetime.now(timezone.utc).isoformat()
        report["result"] = "PASS" if report["cases"] and all(item["status"] == "PASS" for item in report["cases"]) else "FAIL"
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print("Security API %s: %d cases; report %s" % (report["result"], len(report["cases"]), REPORT))
    return 0 if report["result"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
