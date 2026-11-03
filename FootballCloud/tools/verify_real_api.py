"""Read-only deployed REAL/CATALOG HTTP verification against supplied CSV facts.

Run from any directory: python FootballCloud/tools/verify_real_api.py
Writes audit/integration/real-api.json. No login, import, or publication change.
"""
from __future__ import annotations

import collections
import argparse
import csv
import json
import pathlib
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

from http_client import Client, ROOT


OUT = ROOT / "audit" / "integration" / "real-api.json"
WORKSPACE = ROOT.parent
SEASON = "REAL:PL:SEASON:2025-26"
STAGE = "REAL:PL:STAGE:LEAGUE"
HTTP_RETRIES = []


def call(client, path):
    for attempt in range(3):
        request = urllib.request.Request(client.base + path, method="GET")
        try:
            response = client.opener.open(request, timeout=30)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            status, body = response.status, json.load(response)
        if status != 503 or attempt == 2:
            return status, body
        HTTP_RETRIES.append({"path": path, "status": status, "attempt": attempt + 1,
            "requestId": body.get("meta", {}).get("requestId")})
        time.sleep(0.5)


def query(path, **params):
    return path + "?" + urllib.parse.urlencode(params)


def require(checks, label, condition, **evidence):
    checks.append({"name": label, "passed": bool(condition), **evidence})


def fixture_truth(audit):
    path = WORKSPACE / "原始数据/英超现实数据" / "英超2025-26真实数据" / audit["real"]["groups"]["r1"]["path"]
    with path.open(encoding="utf-8-sig", newline="") as stream:
        fixtures = list(csv.DictReader(stream))
    mapping = {key: values[0] for key, values in audit["real"]["team_mapping"]["r1_to_r3"].items()}
    return fixtures, mapping


def standings_truth(fixtures, mapping):
    table = collections.defaultdict(lambda: dict(played=0, wins=0, draws=0, losses=0,
        goalsFor=0, goalsAgainst=0, goalDifference=0, points=0, rank=0, tied=False))
    for row in fixtures:
        if row["finished"].lower() != "true":
            continue
        home = "REAL:PL:TEAM:" + mapping[row["team_h"]]
        away = "REAL:PL:TEAM:" + mapping[row["team_a"]]
        hg, ag = int(row["team_h_score"]), int(row["team_a_score"])
        h, a = table[home], table[away]
        h["played"] += 1; a["played"] += 1
        h["goalsFor"] += hg; h["goalsAgainst"] += ag
        a["goalsFor"] += ag; a["goalsAgainst"] += hg
        if hg > ag:
            h["wins"] += 1; h["points"] += 3; a["losses"] += 1
        elif hg < ag:
            a["wins"] += 1; a["points"] += 3; h["losses"] += 1
        else:
            h["draws"] += 1; a["draws"] += 1; h["points"] += 1; a["points"] += 1
    for entry in table.values():
        entry["goalDifference"] = entry["goalsFor"] - entry["goalsAgainst"]
    ordered = sorted(table, key=lambda team: (-table[team]["points"], -table[team]["goalDifference"], -table[team]["goalsFor"], team))
    for index, team in enumerate(ordered):
        row = table[team]
        previous = table[ordered[index - 1]] if index else None
        same = previous is not None and all(row[key] == previous[key] for key in ("points", "goalDifference", "goalsFor"))
        row["rank"] = previous["rank"] if same else index + 1
        if same:
            row["tied"] = True; previous["tied"] = True
    return dict(table)


def discrepant_player(root):
    data = root / "原始数据/英超现实数据" / "英超2025-26真实数据"
    r2_path = next(data.rglob("2025-26_all_players_gw.csv"))
    r4_paths = list(data.rglob("2025-26_players_stats.csv"))
    fpl = collections.Counter()
    with r2_path.open(encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream):
            fpl[row["player_code"]] += int(row["assists"] or 0)
    for path in r4_paths:
        with path.open(encoding="utf-8-sig", newline="") as stream:
            for row in csv.DictReader(stream):
                if row.get("goalAssists") and row["playerId"] in fpl:
                    pl = int(float(row["goalAssists"]))
                    if fpl[row["playerId"]] != pl:
                        return row["playerId"], fpl[row["playerId"]], pl
    raise AssertionError("No FPL/PL assist discrepancy found in supplied data")


def run(base_url=None):
    client = Client()
    if base_url:
        client.base = base_url.rstrip("/")
    acceptance = urllib.parse.urlparse(client.base).port == 8098
    output = ROOT / "audit" / "integration" / ("real-api-acceptance.json" if acceptance else "real-api.json")
    config_name = "test-runtime.json" if acceptance else "runtime.json"
    config = json.loads((ROOT / ".local" / config_name).read_text(encoding="utf-8"))
    database = config["testDatabase" if acceptance else "database"]
    audit = json.loads((ROOT / "audit" / "data" / "report.json").read_text(encoding="utf-8"))
    publication = json.loads((ROOT / "audit" / "integration" / "initial-publication.json").read_text(encoding="utf-8"))
    fixtures, team_mapping = fixture_truth(audit)
    known = {row["code"]: row for row in fixtures}
    checks = []
    report = {"schemaVersion": "real-http-verification-v1", "baseUrl": client.base, "database": database,
        "activeRelease": publication["activeRelease"], "checks": checks, "requestEvidence": {}}

    all_matches = []
    for page in range(1, 5):
        status, body = call(client, query("/matches", page=page, pageSize=100))
        require(checks, "matches_page_%d_http" % page, status == 200, status=status, requestId=body.get("meta", {}).get("requestId"))
        all_matches.extend(body.get("data", []))
        if page == 1:
            require(checks, "matches_total_380", body.get("meta", {}).get("total") == len(fixtures),
                expected=len(fixtures), actual=body.get("meta", {}).get("total"))
    ids = [row.get("id") for row in all_matches]
    require(checks, "matches_four_pages_complete_unique", len(ids) == len(fixtures) and len(set(ids)) == len(ids), actual=len(ids))
    mismatches = []
    for match in all_matches:
        code = match["id"].split(":")[-1]
        source = known.get(code)
        if source is None or match["homeTeamId"] != "REAL:PL:TEAM:" + team_mapping[source["team_h"]] or \
                match["awayTeamId"] != "REAL:PL:TEAM:" + team_mapping[source["team_a"]] or \
                match["homeGoals"] != int(source["team_h_score"]) or match["awayGoals"] != int(source["team_a_score"]) or \
                match["kickoffUtc"] != source["kickoff_time"]:
            mismatches.append(match["id"])
    require(checks, "all_match_facts_equal_r1_and_team_mapping", not mismatches, mismatches=mismatches[:10])

    status, standings = call(client, query("/standings", seasonId=SEASON))
    truth = standings_truth(fixtures, team_mapping)
    actual_rows = {row["teamId"]: row for row in standings.get("data", {}).get("entries", [])}
    differences = {}
    for team, expected in truth.items():
        actual = actual_rows.get(team, {})
        changed = {key: {"expected": value, "actual": actual.get(key)} for key, value in expected.items() if actual.get(key) != value}
        if changed:
            differences[team] = changed
    require(checks, "standings_20_teams_equal_independent_r1_calculation",
        status == 200 and len(actual_rows) == 20 and not differences,
        status=status, teams=len(actual_rows), differences=differences,
        requestId=standings.get("meta", {}).get("requestId"))

    first_id = ids[0]
    status, detail = call(client, "/matches/" + first_id)
    require(checks, "match_detail_two_team_rows", status == 200 and len(detail.get("data", {}).get("teamStatistics", [])) == 2,
        matchId=first_id, teamRows=len(detail.get("data", {}).get("teamStatistics", [])))
    team_metric_codes = ("possessionPercentage", "totalScoringAtt", "ontargetScoringAtt", "totalPass",
        "accuratePass", "totalTackle", "expectedGoals", "totalYelCard", "totalRedCard", "saves")
    team_stat_differences = []
    for observed in detail.get("data", {}).get("teamStatistics", []):
        source_file = WORKSPACE / "原始数据/英超现实数据" / "英超2025-26真实数据" / observed["sourcePath"]
        with source_file.open(encoding="utf-8-sig", newline="") as stream:
            source = next(row for row in csv.DictReader(stream) if row["matchId"] == first_id.split(":")[-1])
        if observed["rawFields"] != source:
            team_stat_differences.append({"teamId": observed["teamId"], "reason": "rawFields differ"})
        for code in team_metric_codes:
            metric = observed.get("metrics", {}).get(code, {})
            raw = source.get(code)
            expected_quality = "UNKNOWN" if raw is None or raw == "" else "AVAILABLE"
            if metric.get("raw") != raw or metric.get("quality") != expected_quality:
                team_stat_differences.append({"teamId": observed["teamId"], "code": code,
                    "expectedRaw": raw, "actualRaw": metric.get("raw"), "quality": metric.get("quality")})
    require(checks, "team_metrics_and_raw_columns_match_r3", not team_stat_differences,
        matchId=first_id, differences=team_stat_differences[:10])
    anomaly = next(row for row in audit["real"]["historical_grouping_anomalies"]["records"] if int(row["minutes"]) > 0)
    anomaly_match = "REAL:PL:MATCH:" + anomaly["fixture_code"]
    status, anomaly_detail = call(client, "/matches/" + anomaly_match)
    candidates = [row for row in anomaly_detail.get("data", {}).get("playerStatistics", [])
        if row["playerId"] == "REAL:PL:PLAYER:" + anomaly["player_code"]]
    retained = len(candidates) == 1 and candidates[0]["matchTeamId"] is None and \
        candidates[0]["sourceGroupingTeamId"] == "REAL:PL:TEAM:" + anomaly["team_code"] and \
        candidates[0]["attributionQuality"] == "PENDING_REVIEW" and candidates[0]["minutes"] == int(anomaly["minutes"])
    require(checks, "anomalous_player_row_retained_without_false_match_team", status == 200 and retained,
        matchId=anomaly_match, playerId="REAL:PL:PLAYER:" + anomaly["player_code"], logicalRow=anomaly["logical_row"],
        observed=candidates[:1])
    r2_file = WORKSPACE / "原始数据/英超现实数据" / "英超2025-26真实数据" / audit["real"]["groups"]["r2"]["path"]
    with r2_file.open(encoding="utf-8-sig", newline="") as stream:
        zero_card = next(row for row in csv.DictReader(stream) if row["minutes"] == "0" and
            (int(row["yellow_cards"] or 0) or int(row["red_cards"] or 0)))
    zero_match = "REAL:PL:MATCH:" + zero_card["fixture_code"]
    status, zero_detail = call(client, "/matches/" + zero_match)
    zero_rows = [row for row in zero_detail.get("data", {}).get("playerStatistics", [])
        if row["playerId"] == "REAL:PL:PLAYER:" + zero_card["player_code"]]
    require(checks, "zero_minute_card_record_retained", status == 200 and len(zero_rows) == 1 and
        zero_rows[0]["minutes"] == 0 and zero_rows[0]["yellowCards"] == int(zero_card["yellow_cards"]) and
        zero_rows[0]["redCards"] == int(zero_card["red_cards"]), matchId=zero_match,
        playerId="REAL:PL:PLAYER:" + zero_card["player_code"], observed=zero_rows[:1])

    status, teams = call(client, query("/teams", pageSize=1))
    require(checks, "catalog_20_teams", status == 200 and teams.get("meta", {}).get("total") == 20,
        actual=teams.get("meta", {}).get("total"))
    status, players = call(client, query("/players", pageSize=1))
    require(checks, "catalog_884_players", status == 200 and players.get("meta", {}).get("total") == 884,
        actual=players.get("meta", {}).get("total"))
    status, team_filter = call(client, query("/matches", teamId="REAL:PL:TEAM:3", pageSize=100))
    require(checks, "team_match_filter_38", status == 200 and team_filter.get("meta", {}).get("total") == 38 and
        all("REAL:PL:TEAM:3" in (m["homeTeamId"], m["awayTeamId"]) for m in team_filter.get("data", [])),
        actual=team_filter.get("meta", {}).get("total"))
    status, gameweek = call(client, query("/matches", gameweek=1, pageSize=100))
    require(checks, "gameweek_filter_10", status == 200 and gameweek.get("meta", {}).get("total") == 10 and
        all(m["sourceGameweek"] == 1 for m in gameweek.get("data", [])), actual=gameweek.get("meta", {}).get("total"))
    first_day = fixtures[0]["kickoff_time"][:10]
    expected_day = {"REAL:PL:MATCH:" + row["code"] for row in fixtures if row["kickoff_time"].startswith(first_day)}
    status, dated = call(client, query("/matches", date=first_day, pageSize=100))
    require(checks, "match_date_filter_matches_r1", status == 200 and
        {m["id"] for m in dated.get("data", [])} == expected_day and dated.get("meta", {}).get("total") == len(expected_day),
        date=first_day, expected=len(expected_day), actual=dated.get("meta", {}).get("total"))
    status, second_page = call(client, query("/players", page=2, pageSize=1))
    require(checks, "player_pagination_disjoint", status == 200 and
        second_page.get("data", [{}])[0].get("id") != players.get("data", [{}])[0].get("id") and
        second_page.get("meta", {}).get("total") == 884,
        first=players.get("data", [{}])[0].get("id"), second=second_page.get("data", [{}])[0].get("id"))
    status, arsenal = call(client, query("/teams", keyword="Arsenal", seasonId=SEASON))
    require(checks, "team_keyword_season_filter", status == 200 and arsenal.get("meta", {}).get("total") == 1 and
        arsenal.get("data", [{}])[0].get("id") == "REAL:PL:TEAM:3", actual=arsenal.get("meta", {}).get("total"))
    status, scoped = call(client, query("/competitions", scope="REAL", capability="fixtures"))
    require(checks, "competition_scope_capability_filter", status == 200 and scoped.get("meta", {}).get("total") == 1 and
        scoped.get("data", [{}])[0].get("id") == "REAL:PL:COMP:PL", actual=scoped.get("meta", {}).get("total"))
    status, league_players = call(client, query("/players", competitionId="REAL:PL:COMP:PL", pageSize=1))
    require(checks, "player_competition_filter_884", status == 200 and league_players.get("meta", {}).get("total") == 884,
        actual=league_players.get("meta", {}).get("total"))
    source_player_codes = set()
    with r2_file.open(encoding="utf-8-sig", newline="") as stream:
        source_player_codes.update(row["player_code"] for row in csv.DictReader(stream) if row["team_code"] == "3")
    for path in (WORKSPACE / "原始数据/英超现实数据" / "英超2025-26真实数据").rglob("2025-26_players_stats.csv"):
        with path.open(encoding="utf-8-sig", newline="") as stream:
            source_player_codes.update(row["playerId"] for row in csv.DictReader(stream) if row["team_id"] == "3")
    status, filtered_players = call(client, query("/players", teamId="REAL:PL:TEAM:3", pageSize=100))
    observed_codes = {row["id"].split(":")[-1] for row in filtered_players.get("data", [])}
    require(checks, "player_team_filter_matches_r2_r4_union", status == 200 and
        observed_codes == source_player_codes and filtered_players.get("meta", {}).get("total") == len(source_player_codes),
        expected=len(source_player_codes), actual=filtered_players.get("meta", {}).get("total"),
        missing=sorted(source_player_codes - observed_codes)[:10], extra=sorted(observed_codes - source_player_codes)[:10])

    player_code, fpl_assists, pl_assists = discrepant_player(WORKSPACE)
    status, statistics = call(client, "/players/REAL:PL:PLAYER:" + player_code + "/statistics")
    season_rows = statistics.get("data", {}).get("plSeasonObservations", [])
    observed_fpl = statistics.get("data", {}).get("fplDerived", {}).get("fplAssists")
    observed_pl = season_rows[0].get("plGoalAssists") if season_rows else None
    require(checks, "fpl_and_pl_assists_remain_distinct", status == 200 and observed_fpl == fpl_assists and observed_pl == pl_assists and observed_fpl != observed_pl,
        playerId="REAL:PL:PLAYER:" + player_code, expectedFpl=fpl_assists, expectedPl=pl_assists,
        actualFpl=observed_fpl, actualPl=observed_pl)
    leaderboard_totals = {}
    for metric in ("FPL_ASSISTS", "PL_GOAL_ASSISTS"):
        entries = []
        total = None
        page = 1
        while total is None or len(entries) < total:
            status, response = call(client, query("/leaderboards", metricDefinitionId=metric,
                seasonId=SEASON, page=page, pageSize=100))
            if status != 200:
                break
            total = response.get("meta", {}).get("total", 0)
            entries.extend(response.get("data", {}).get("entries", []))
            page += 1
            if page > 20:
                break
        leaderboard_totals[metric] = {"status": status, "rows": len(entries), "declaredRows": total,
            "sum": sum(item["value"] for item in entries)}
    require(checks, "fpl_and_pl_assist_leaderboards_keep_source_totals",
        leaderboard_totals["FPL_ASSISTS"]["sum"] == audit["real"]["cross_source_totals"]["r2_assists_fpl"] and
        leaderboard_totals["PL_GOAL_ASSISTS"]["sum"] == audit["real"]["cross_source_totals"]["r4_assists_pl_nonempty"] and
        all(item["status"] == 200 and item["rows"] == item["declaredRows"] for item in leaderboard_totals.values()),
        observed=leaderboard_totals)
    unsupported_status, unsupported = call(client, query("/leaderboards", metricDefinitionId="BPS_AS_MATCH_RATING", seasonId=SEASON))
    require(checks, "fpl_bps_not_exposed_as_match_rating", unsupported_status == 422 and
        unsupported.get("error", {}).get("code") == "UNSUPPORTED_METRIC", status=unsupported_status,
        errorCode=unsupported.get("error", {}).get("code"))

    probe = "unpublished-probe"
    real_path = query("/matches", pageSize=1, realPublicationId=probe)
    catalog_path = query("/players", pageSize=1, catalogPublicationId=probe)
    real_status, real_probe = call(client, real_path)
    catalog_status, catalog_probe = call(client, catalog_path)
    release_status, release_probe = call(client, query("/matches", pageSize=1, releaseId=probe))
    report["requestEvidence"]["publicationOverride"] = {
        "real": {"path": real_path, "status": real_status, "total": real_probe.get("meta", {}).get("total"),
            "requestId": real_probe.get("meta", {}).get("requestId")},
        "catalog": {"path": catalog_path, "status": catalog_status, "total": catalog_probe.get("meta", {}).get("total"),
            "requestId": catalog_probe.get("meta", {}).get("requestId")},
        "unknownRelease": {"status": release_status, "errorCode": release_probe.get("error", {}).get("code"),
            "requestId": release_probe.get("meta", {}).get("requestId")},
    }
    require(checks, "direct_unpublished_publication_override_rejected",
        real_status in (400, 403, 404, 422) and catalog_status in (400, 403, 404, 422),
        realStatus=real_status, catalogStatus=catalog_status,
        note="HTTP 200 on arbitrary publication ID indicates request parameter bypass; no unpublished data was read by this probe")
    require(checks, "unknown_release_rejected", release_status == 404 and release_probe.get("error", {}).get("code") == "NOT_FOUND",
        status=release_status, errorCode=release_probe.get("error", {}).get("code"))

    report["passed"] = sum(item["passed"] for item in checks)
    report["failed"] = len(checks) - report["passed"]
    report["result"] = "PASS" if report["failed"] == 0 else "FAIL"
    report["requestEvidence"]["transientRetries"] = HTTP_RETRIES
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"report": str(output), "passed": report["passed"], "failed": report["failed"],
        "failedChecks": [item["name"] for item in checks if not item["passed"]]}, ensure_ascii=False))
    return 0 if report["failed"] == 0 else 1


if __name__ == "__main__":
    try:
        parser = argparse.ArgumentParser()
        parser.add_argument("--base-url", default=None)
        args = parser.parse_args()
        sys.exit(run(args.base_url))
    except Exception as error:
        print("verification failed before report completion: " + repr(error), file=sys.stderr)
        sys.exit(2)
