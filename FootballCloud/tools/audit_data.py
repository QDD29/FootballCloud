"""Read-only audit of the supplied real PL directory/ZIP and FC 26 ZIP.

Usage: python FootballCloud/tools/audit_data.py [--root PROJECT] [--output JSON]
No archive member is extracted or executed. JSON is deterministic for fixed inputs.
"""
from __future__ import annotations

import argparse
import collections
import csv
import decimal
import hashlib
import io
import json
import pathlib
import re
import sys
import zipfile


MAX_MEMBERS = 10000
MAX_MEMBER_BYTES = 512 * 1024 * 1024
MAX_TOTAL_BYTES = 2 * 1024 * 1024 * 1024


def sha256_file(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def csv_data(data):
    text = data.decode("utf-8-sig")
    reader = csv.DictReader(io.StringIO(text, newline=""))
    fields = reader.fieldnames or []
    rows = list(reader)
    return fields, rows


def compact_file(path, data):
    fields, rows = csv_data(data)
    return {
        "path": path, "sha256": sha256_bytes(data), "bytes": len(data),
        "columns": len(fields), "fields": fields, "rows": len(rows),
        "duplicate_headers": sorted(k for k, v in collections.Counter(fields).items() if v > 1),
        "malformed_rows": sum(None in row for row in rows),
    }, rows


def safe_members(archive):
    infos = archive.infolist()
    total = sum(item.file_size for item in infos)
    issues = []
    if len(infos) > MAX_MEMBERS:
        issues.append("member_count_limit")
    if total > MAX_TOTAL_BYTES:
        issues.append("uncompressed_total_limit")
    seen = set()
    for info in infos:
        name = info.filename.replace("\\", "/")
        parts = name.split("/")
        if name.startswith("/") or re.match(r"^[A-Za-z]:", name) or ".." in parts:
            issues.append({"path": info.filename, "problem": "path_traversal"})
        if info.file_size > MAX_MEMBER_BYTES:
            issues.append({"path": info.filename, "problem": "member_size_limit"})
        if name in seen:
            issues.append({"path": info.filename, "problem": "duplicate_archive_path"})
        seen.add(name)
    return {"entries": len(infos), "uncompressed_bytes": total,
            "largest_member_bytes": max((i.file_size for i in infos), default=0),
            "issues": issues}


def duplicate_values(rows, fields):
    count = collections.Counter(tuple(row.get(f) for f in fields) for row in rows)
    return sum(v - 1 for v in count.values() if v > 1)


def numeric_sum(rows, field):
    total = 0
    for row in rows:
        raw = row.get(field, "")
        if raw:
            number = decimal.Decimal(raw)
            if number != number.to_integral_value():
                raise ValueError("nonintegral value for " + field + ": " + raw)
            total += int(number)
    return total


def sample_rows(rows, fields, limit=5):
    return [{"logical_row": i + 2, **{f: row.get(f) for f in fields}}
            for i, row in enumerate(rows) if i < limit]


def audit(root):
    real_dir = root / "原始数据/英超现实数据" / "英超2025-26真实数据"
    real_zip = root / "原始数据/英超现实数据" / "英超2025-26真实数据.zip"
    fc_zip = root / "原始数据/FC数据" / "FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip"
    result = {"schema_version": "audit-data-v1", "inputs": {}, "real": {}, "fc": {}, "findings": []}
    for label, path in (("real_zip", real_zip), ("fc_zip", fc_zip)):
        result["inputs"][label] = {"path": str(path), "exists": path.is_file(),
                                    "bytes": path.stat().st_size if path.is_file() else None,
                                    "sha256": sha256_file(path) if path.is_file() else None}
    if not real_dir.is_dir() or not real_zip.is_file() or not fc_zip.is_file():
        raise FileNotFoundError("Expected real directory, real ZIP, and FC ZIP")

    real_files = sorted((p for p in real_dir.rglob("*") if p.is_file()), key=lambda p: p.as_posix())
    result["inputs"]["real_directory"] = {"path": str(real_dir), "files": len(real_files)}
    real_csv = {}
    real_file_info = []
    for path in real_files:
        relative = path.relative_to(real_dir).as_posix()
        data = path.read_bytes()
        if path.suffix.lower() == ".csv":
            info, rows = compact_file(relative, data)
            real_csv[relative] = rows
            real_file_info.append(info)
        else:
            real_file_info.append({"path": relative, "sha256": sha256_bytes(data), "bytes": len(data)})
    result["real"]["files"] = real_file_info
    with zipfile.ZipFile(real_zip) as archive:
        safety = safe_members(archive)
        result["real"]["zip_safety"] = safety
        if safety["issues"]:
            result["findings"].append("real_zip_safety_issues")
        else:
            names = {i.filename: i for i in archive.infolist() if not i.is_dir()}
            comparisons = []
            for path in real_files:
                rel = path.relative_to(real_dir).as_posix()
                matches = [n for n in names if n == rel or n.endswith("/" + rel)]
                comparisons.append({"path": rel, "archive_matches": matches,
                                    "same_sha256": len(matches) == 1 and
                                    sha256_bytes(archive.read(matches[0])) == sha256_file(path)})
            result["real"]["zip_directory_comparison"] = {
                "matched": sum(x["same_sha256"] for x in comparisons),
                "total_directory_files": len(comparisons),
                "mismatches": [x for x in comparisons if not x["same_sha256"]],
            }

    def only(suffix):
        matched = [(p, rows) for p, rows in real_csv.items() if p.endswith(suffix)]
        if len(matched) != 1:
            raise ValueError("Expected exactly one " + suffix)
        return matched[0]

    r1_path, r1 = only("2025-26_all_fixtures.csv")
    r2_path, r2 = only("2025-26_all_players_gw.csv")
    r3_files = [(p, rows) for p, rows in real_csv.items() if "/events_stats/" in p]
    r4_files = [(p, rows) for p, rows in real_csv.items() if "/players_stats/" in p]
    r3 = [row for _, rows in r3_files for row in rows]
    r4 = [row for _, rows in r4_files for row in rows]
    match = {row["code"]: row for row in r1}
    match_ids = set(match)
    team_map = collections.defaultdict(set)
    reverse_team_map = collections.defaultdict(set)
    match_team = collections.defaultdict(list)
    match_venue = collections.defaultdict(list)
    for path, rows in r3_files:
        for logical_row, row in enumerate(rows, 2):
            code = row["matchId"]
            team = row["team_id"]
            match_team[code].append(team)
            match_venue[code].append(row["venue"])
            if code in match:
                venue = row["venue"].lower()
                side = "team_h" if venue.startswith("h") else "team_a" if venue.startswith("a") else None
                if side:
                    team_map[match[code][side]].add(team)
                    reverse_team_map[team].add(match[code][side])
    historical = []
    for logical_row, row in enumerate(r2, 2):
        if row["fixture_code"] in match_ids and row["team_code"] not in match_team[row["fixture_code"]]:
            historical.append({"path": r2_path, "logical_row": logical_row,
                               "fixture_code": row["fixture_code"],
                               "player_code": row["player_code"], "team_code": row["team_code"],
                               "minutes": row["minutes"]})
    r2_ids = {r["player_code"] for r in r2}
    r4_ids = {r["playerId"] for r in r4}
    result["real"].update({
        "groups": {"r1": {"path": r1_path, "rows": len(r1), "unique_code": len(match_ids),
                           "duplicate_code": duplicate_values(r1, ["code"]),
                           "finished_true": sum(r["finished"].lower() == "true" for r in r1),
                           "kickoff_min": min(r["kickoff_time"] for r in r1),
                           "kickoff_max": max(r["kickoff_time"] for r in r1)},
                   "r2": {"path": r2_path, "rows": len(r2), "unique_player_code": len(r2_ids),
                           "duplicate_player_match": duplicate_values(r2, ["player_code", "fixture_code"]),
                           "missing_fixture_refs": sum(r["fixture_code"] not in match_ids for r in r2),
                           "zero_minutes": sum(r["minutes"] == "0" for r in r2),
                           "positive_minutes": sum(r["minutes"].isdigit() and int(r["minutes"]) > 0 for r in r2),
                           "zero_minutes_with_cards": sum(r["minutes"] == "0" and
                               (numeric_sum([r], "yellow_cards") + numeric_sum([r], "red_cards")) > 0 for r in r2)},
                   "r3": {"files": len(r3_files), "rows": len(r3),
                           "column_range": [min(len(next(f for f in real_file_info if f["path"] == p)["fields"]) for p, _ in r3_files),
                                            max(len(next(f for f in real_file_info if f["path"] == p)["fields"]) for p, _ in r3_files)],
                           "union_columns": len(set().union(*(set(next(f for f in real_file_info if f["path"] == p)["fields"]) for p, _ in r3_files))),
                           "orphan_match_refs": sum(r["matchId"] not in match_ids for r in r3),
                           "duplicate_match_team": duplicate_values(r3, ["matchId", "team_id"]),
                           "matches_with_two_team_rows": sum(len(match_team[c]) == 2 for c in match_ids),
                           "missing_ontargetScoringAtt": sum(not r.get("ontargetScoringAtt") for r in r3),
                           "missing_saves": sum(not r.get("saves") for r in r3)},
                   "r4": {"files": len(r4_files), "rows": len(r4), "unique_playerId": len(r4_ids),
                           "duplicate_playerId": duplicate_values(r4, ["playerId"]),
                           "column_range": [min(len(next(f for f in real_file_info if f["path"] == p)["fields"]) for p, _ in r4_files),
                                            max(len(next(f for f in real_file_info if f["path"] == p)["fields"]) for p, _ in r4_files)],
                           "union_columns": len(set().union(*(set(next(f for f in real_file_info if f["path"] == p)["fields"]) for p, _ in r4_files))),
                           "missing": {f: sum(not r.get(f) for r in r4) for f in ("goals", "goalAssists", "appearances", "timePlayed")}},
                   "id_overlap": {"both": len(r2_ids & r4_ids), "union": len(r2_ids | r4_ids),
                                  "only_r2": len(r2_ids - r4_ids), "only_r4": len(r4_ids - r2_ids)}},
        "team_mapping": {"r1_to_r3": {k: sorted(v) for k, v in sorted(team_map.items())},
                         "non_one_to_one_r1": {k: sorted(v) for k, v in team_map.items() if len(v) != 1},
                         "non_one_to_one_r3": {k: sorted(v) for k, v in reverse_team_map.items() if len(v) != 1},
                         "match_team_counts": dict(sorted(collections.Counter(len(match_team[c]) for c in match_ids).items())),
                         "match_venue_counts": {"/".join(k): v for k, v in sorted(collections.Counter(tuple(sorted(match_venue[c])) for c in match_ids).items())}},
        "historical_grouping_anomalies": {"rows": len(historical),
                                          "players": len({x["player_code"] for x in historical}),
                                          "positive_minutes": sum(x["minutes"].isdigit() and int(x["minutes"]) > 0 for x in historical),
                                          "records": historical},
        "cross_source_totals": {"fixture_goals": sum(int(r["team_h_score"]) + int(r["team_a_score"]) for r in r1 if r["team_h_score"] and r["team_a_score"]),
                                "r2_goals_scored": numeric_sum(r2, "goals_scored"),
                                "r2_own_goals": numeric_sum(r2, "own_goals"),
                                "r2_assists_fpl": numeric_sum(r2, "assists"),
                                "r4_goals_nonempty": numeric_sum(r4, "goals"),
                                "r4_assists_pl_nonempty": numeric_sum(r4, "goalAssists")},
    })

    with zipfile.ZipFile(fc_zip) as archive:
        safety = safe_members(archive)
        result["fc"]["zip_safety"] = safety
        if safety["issues"]:
            result["findings"].append("fc_zip_safety_issues")
            return result
        names = [i.filename for i in archive.infolist() if not i.is_dir()]
        fc_csv = {}
        fc_files = []
        for name in names:
            if name.lower().endswith(".csv"):
                data = archive.read(name)
                info, rows = compact_file(name, data)
                fc_files.append(info)
                fc_csv[name] = rows
        result["fc"]["csv_files"] = fc_files
        def fc_only(suffix):
            found = [(p, rows) for p, rows in fc_csv.items() if p.endswith(suffix)]
            if len(found) != 1:
                raise ValueError("Expected exactly one FC " + suffix)
            return found[0]
        g1_path, g1 = fc_only("pl_players_full_from_save.csv")
        g2_path, g2 = fc_only("pl_teams_full_from_save.csv")
        g3_path, g3 = fc_only("pl_roster_20260925_082335.csv")
        g4_path, g4 = fc_only("pl_fixtures_20260925_082335.csv")
        g5_path, g5 = fc_only("pl_stats_20260925_082335.csv")
        image_path, image = fc_only("image_link_index.csv")
        manifest_path, manifest = fc_only("FILE_MANIFEST_SHA256.csv")
        attr_fields = next(f["fields"] for f in fc_files if f["path"] == g1_path)
        direct = ("overallrating potential acceleration sprintspeed agility balance reactions composure finishing shotpower longshots volleys penalties shortpassing longpassing vision crossing freekickaccuracy curve ballcontrol dribbling interceptions defensiveawareness standingtackle slidingtackle stamina strength jumping aggression gkdiving gkhandling gkkicking gkreflexes gkpositioning").split()
        attr = {}
        for field in direct:
            values = [int(r[field]) for r in g1 if r.get(field, "").lstrip("-").isdigit()]
            attr[field] = {"present_column": field in attr_fields, "numeric_rows": len(values),
                           "missing_rows": len(g1) - len(values),
                           "min": min(values) if values else None, "max": max(values) if values else None}
        g1_ids = {r["playerid"] for r in g1}
        g2_ids = {r["teamid"] for r in g2}
        g3_ids = {r["playerid"] for r in g3}
        g1_by_id = {r["playerid"]: r for r in g1}
        g3_by_id = {r["playerid"]: r for r in g3}
        g5_pl = [r for r in g5 if r["compobjid"] == "821"]
        manifest_checks = []
        for row in manifest:
            target = row["archive_path"].replace("\\", "/")
            matches = [n for n in names if n == target or n.endswith("/" + target)]
            status = "missing" if not matches else "ambiguous" if len(matches) != 1 else "ok"
            if status == "ok":
                data = archive.read(matches[0])
                if len(data) != int(row["bytes"]) or sha256_bytes(data).lower() != row["sha256"].lower():
                    status = "mismatch"
            manifest_checks.append({"archive_path": target, "status": status})
        result["fc"].update({
            "groups": {
                "g1": {"path": g1_path, "rows": len(g1), "columns": len(attr_fields),
                       "unique_playerid": len(g1_ids), "duplicate_playerid": duplicate_values(g1, ["playerid"]),
                       "missing_team_refs": sum(r["teamid"] not in g2_ids for r in g1),
                       "sample": sample_rows(g1, ["playerid", "player_name", "teamid", "team_name", "overallrating", "potential"], 3)},
                "g2": {"path": g2_path, "rows": len(g2), "unique_teamid": len(g2_ids),
                       "duplicate_teamid": duplicate_values(g2, ["teamid"])},
                "g3": {"path": g3_path, "rows": len(g3), "unique_playerid": len(g3_ids),
                       "only_g3_playerids": len(g3_ids - g1_ids), "only_g1_playerids": len(g1_ids - g3_ids),
                       "team_mismatches_with_g1": sum(g1_by_id[k]["teamid"] != g3_by_id[k]["teamid"] for k in g1_ids & g3_ids),
                       "name_mismatches_with_g1": sum(g1_by_id[k]["player_name"] != g3_by_id[k]["player_name"] for k in g1_ids & g3_ids),
                       "game_dates": dict(sorted(collections.Counter(r["game_date"] for r in g3).items())),
                       "missing_team_refs": sum(r["teamid"] not in g2_ids for r in g3)},
                "g4": {"path": g4_path, "rows": len(g4), "unique_fixture_id": len({r["fixture_id"] for r in g4}),
                       "duplicate_fixture_id": duplicate_values(g4, ["fixture_id"])},
                "g5": {"path": g5_path, "rows": len(g5),
                       "competition_ids": dict(sorted(collections.Counter(r["compobjid"] for r in g5).items())),
                       "pl_821_rows": len(g5_pl), "pl_821_players": len({r["playerid"] for r in g5_pl}),
                       "pl_only_stats_players": len({r["playerid"] for r in g5_pl} - g1_ids),
                       "pl_multiple_team_players": sum(v > 1 for v in collections.Counter(r["playerid"] for r in g5_pl).values())},
            },
            "direct_attributes": attr,
            "image_index": {"path": image_path, "rows": len(image),
                            "status_counts": dict(sorted(collections.Counter(r["status"] for r in image).items())),
                            "kind_counts": dict(sorted(collections.Counter(r["kind"] for r in image).items()))},
            "manifest": {"path": manifest_path, "rows": len(manifest),
                         "status_counts": dict(sorted(collections.Counter(r["status"] for r in manifest_checks).items())),
                         "problems": [r for r in manifest_checks if r["status"] != "ok"]},
        })
    real = result["real"]
    fc = result["fc"]
    result["checks"] = {
        "real_zip_matches_directory": real["zip_directory_comparison"]["matched"] == real["zip_directory_comparison"]["total_directory_files"],
        "real_fixture_codes_unique": real["groups"]["r1"]["duplicate_code"] == 0,
        "real_player_match_keys_unique": real["groups"]["r2"]["duplicate_player_match"] == 0,
        "real_fixture_references_resolve": real["groups"]["r2"]["missing_fixture_refs"] == 0 and real["groups"]["r3"]["orphan_match_refs"] == 0,
        "real_two_team_rows_per_match": real["groups"]["r3"]["matches_with_two_team_rows"] == real["groups"]["r1"]["rows"],
        "real_team_ids_map_one_to_one": not real["team_mapping"]["non_one_to_one_r1"] and not real["team_mapping"]["non_one_to_one_r3"],
        "fc_player_ids_unique": fc["groups"]["g1"]["duplicate_playerid"] == 0,
        "fc_team_ids_unique": fc["groups"]["g2"]["duplicate_teamid"] == 0,
        "fc_roster_matches_offline": not any(fc["groups"]["g3"][key] for key in
              ("only_g1_playerids", "only_g3_playerids", "team_mismatches_with_g1", "name_mismatches_with_g1")),
        "fc_manifest_hashes_match": not fc["manifest"]["problems"],
        "fc_zip_safety": not fc["zip_safety"]["issues"],
        "real_zip_safety": not real["zip_safety"]["issues"],
    }
    result["findings"].extend(k for k, ok in result["checks"].items() if not ok)
    if historical:
        result["findings"].append("real_source_grouping_not_match_participant")
    if fc["groups"]["g5"]["pl_only_stats_players"]:
        result["findings"].append("fc_pl_stats_without_full_attributes")
    if fc["image_index"]["status_counts"].get("missing", 0):
        result["findings"].append("fc_images_missing")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=pathlib.Path, default=pathlib.Path(__file__).resolve().parents[2])
    parser.add_argument("--output", type=pathlib.Path,
                        default=pathlib.Path(__file__).resolve().parents[1] / "audit" / "data" / "report.json")
    args = parser.parse_args()
    result = audit(args.root.resolve())
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps({"output": str(args.output), "findings": result["findings"],
                      "real_files": len(result["real"]["files"]),
                      "fc_csv_files": len(result["fc"]["csv_files"])}, ensure_ascii=False))


if __name__ == "__main__":
    try:
        main()
    except (FileNotFoundError, ValueError, UnicodeError, zipfile.BadZipFile) as error:
        print(f"audit failed: {error}", file=sys.stderr)
        sys.exit(2)
