#!/usr/bin/env python3
"""Safely extract only indexed PNG media from the FC26 resource archive.

The archive is data, never code: this script reads the indexed CSV rows and PNG
members only. It does not extract or run Lua, executables, or unrelated files.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import os
import re
import sys
import zipfile
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Dict, Iterable, List, Optional, Tuple


ARCHIVE_ROOT = "FC26_LiveStart_2026-05-25_PL_Data_2D"
MAX_MEMBER_BYTES = 8 * 1024 * 1024
MAX_TOTAL_BYTES = 256 * 1024 * 1024
KIND_MAP = {
    "player_portrait": "player",
    "team_crest": "team",
    "league_logo": "league",
    "kit_preview": "kit",
}
PNG_HEADER = b"\x89PNG\r\n\x1a\n"


def safe_member_path(value: str) -> str:
    """Return a safe archive-relative PNG path or reject it."""
    if not value or "\\" in value:
        raise ValueError("PNG path must be a non-empty POSIX archive path")
    path = PurePosixPath(value)
    if path.is_absolute() or any(part in ("", ".", "..") for part in path.parts):
        raise ValueError("unsafe path component in PNG path: %r" % value)
    if not value.startswith("images/png/") or path.suffix.lower() != ".png":
        raise ValueError("indexed resource is outside images/png or is not PNG: %r" % value)
    return path.as_posix()


def ensure_under(parent: Path, relative: str) -> Path:
    destination = parent.joinpath(*PurePosixPath(relative).parts).resolve()
    if not destination.is_relative_to(parent.resolve()):
        raise ValueError("resolved output path escapes media directory")
    return destination


def read_index(archive: zipfile.ZipFile, prefix: str) -> List[dict]:
    member = prefix + "/image_link_index.csv"
    with archive.open(member) as raw:
        stream = io.TextIOWrapper(raw, encoding="utf-8-sig", newline="")
        rows = list(csv.DictReader(stream))
    expected = {
        "kind", "object_id", "player_name", "in_current_roster", "teamid",
        "team_name", "leagueid", "status", "match_type", "game_relative_path",
        "dds_file", "png_file",
    }
    if not rows or not expected.issubset(rows[0].keys()):
        raise ValueError("image_link_index.csv has unexpected or missing columns")
    return rows


def read_game_player_metadata(archive: zipfile.ZipFile, prefix: str) -> Dict[str, dict]:
    member = prefix + "/data/offline/pl_players_full_from_save.csv"
    with archive.open(member) as raw:
        stream = io.TextIOWrapper(raw, encoding="utf-8-sig", newline="")
        rows = csv.DictReader(stream)
        return {
            str(row.get("playerid", "")): row
            for row in rows if row.get("playerid")
        }


def png_info(payload: bytes) -> Tuple[int, int]:
    if len(payload) < 24 or payload[:8] != PNG_HEADER or payload[12:16] != b"IHDR":
        raise ValueError("indexed member is not a valid PNG header")
    return int.from_bytes(payload[16:20], "big"), int.from_bytes(payload[20:24], "big")


def write_generated(path: Path, payload: bytes, force: bool) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        current = path.read_bytes()
        if current == payload:
            return
        if not force:
            raise FileExistsError("refusing to replace different generated file: %s (use --force)" % path)
    temporary = path.with_suffix(path.suffix + ".tmp")
    temporary.write_bytes(payload)
    os.replace(temporary, path)


def parse_real_players(path: Path) -> List[dict]:
    data = json.loads(path.read_text(encoding="utf-8-sig"))
    if isinstance(data, dict):
        data = data.get("data", data)
        if isinstance(data, dict):
            data = data.get("items", [])
    if not isinstance(data, list):
        raise ValueError("REAL player input must be an API data array or data.items object")
    return [row for row in data if isinstance(row, dict) and row.get("id") and row.get("name")]


def normalized_name(value: str) -> str:
    import unicodedata

    normalized = unicodedata.normalize("NFKD", value).casefold()
    without_marks = "".join(char for char in normalized if not unicodedata.combining(char))
    return "".join(char for char in without_marks if char.isalnum())


def candidate_csv(real_path: Path, game_players: List[dict]) -> bytes:
    real_players = parse_real_players(real_path)
    game_by_name: Dict[str, List[dict]] = {}
    for player in game_players:
        key = normalized_name(player.get("name", ""))
        if key:
            game_by_name.setdefault(key, []).append(player)
    output = io.StringIO(newline="")
    fields = [
        "review_status", "candidate_rule", "normalized_name", "game_player_id",
        "game_player_name", "game_team_id", "game_team_name", "real_player_id",
        "real_player_name", "real_source_path", "team_evidence",
    ]
    writer = csv.DictWriter(output, fieldnames=fields)
    writer.writeheader()
    for real in real_players:
        key = normalized_name(str(real["name"]))
        if not key:
            continue
        for game in game_by_name.get(key, []):
            writer.writerow({
                "review_status": "CANDIDATE_REQUIRES_HUMAN_REVIEW",
                "candidate_rule": "name_equal_after_case_and_diacritic_normalization",
                "normalized_name": key,
                "game_player_id": game["game_player_id"],
                "game_player_name": game["name"],
                "game_team_id": game.get("team_id", ""),
                "game_team_name": game.get("team_name", ""),
                "real_player_id": real["id"],
                "real_player_name": real["name"],
                "real_source_path": real.get("sourcePath", ""),
                "team_evidence": "NOT_VERIFIED_BY_IMAGE_INDEX",
            })
    return output.getvalue().encode("utf-8-sig")


def game_teams(archive: zipfile.ZipFile, prefix: str) -> List[dict]:
    member = prefix + "/data/offline/pl_players_full_from_save.csv"
    by_id: Dict[str, str] = {}
    with archive.open(member) as raw:
        stream = io.TextIOWrapper(raw, encoding="utf-8-sig", newline="")
        for row in csv.DictReader(stream):
            team_id = str(row.get("teamid", ""))
            team_name = str(row.get("team_name", ""))
            if team_id and team_name:
                prior = by_id.setdefault(team_id, team_name)
                if prior != team_name:
                    raise ValueError("FC team id has conflicting names in source data: %s" % team_id)
    return [{"id": key, "name": value} for key, value in sorted(by_id.items(), key=lambda item: int(item[0]))]


def team_candidate_csv(real_path: Path, game_team_rows: List[dict]) -> bytes:
    real_data = json.loads(real_path.read_text(encoding="utf-8-sig"))
    if isinstance(real_data, dict):
        real_data = real_data.get("data", real_data)
        if isinstance(real_data, dict):
            real_data = real_data.get("items", [])
    if not isinstance(real_data, list):
        raise ValueError("REAL team input must be an API data array or data.items object")
    by_name: Dict[str, List[dict]] = {}
    for team in real_data:
        if not isinstance(team, dict) or not team.get("id") or not team.get("name"):
            continue
        by_name.setdefault(normalized_name(str(team["name"])), []).append(team)
    output = io.StringIO(newline="")
    fields = ["review_status", "candidate_rule", "game_team_id", "game_team_name", "real_team_id", "real_team_name", "real_source_path", "numeric_ids_equal"]
    writer = csv.DictWriter(output, fieldnames=fields)
    writer.writeheader()
    for game in game_team_rows:
        key = normalized_name(str(game["name"]))
        if not key:
            continue
        for real in by_name.get(key, []):
            real_numeric = str(real.get("sourceId", ""))
            writer.writerow({
                "review_status": "CANDIDATE_REQUIRES_HUMAN_REVIEW",
                "candidate_rule": "team_name_equal_after_case_and_diacritic_normalization",
                "game_team_id": game["id"],
                "game_team_name": game["name"],
                "real_team_id": real["id"],
                "real_team_name": real["name"],
                "real_source_path": real.get("sourcePath", ""),
                "numeric_ids_equal": str(str(game["id"]) == real_numeric).lower(),
            })
    return output.getvalue().encode("utf-8-sig")


def main() -> int:
    here = Path(__file__).resolve().parents[1]
    webapp = here / "football-portal" / "src" / "main" / "webapp"
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", required=True, type=Path, help="source FC26 data ZIP (read-only)")
    parser.add_argument("--webapp", type=Path, default=webapp, help="portal webapp root")
    parser.add_argument("--real-players-json", type=Path, help="optional read-only published REAL players response for candidate generation")
    parser.add_argument("--real-teams-json", type=Path, help="optional read-only published REAL teams response for candidate generation")
    parser.add_argument("--force", action="store_true", help="replace differing files inside the dedicated media outputs")
    args = parser.parse_args()
    if not args.archive.is_file():
        parser.error("archive does not exist: %s" % args.archive)

    assets = args.webapp.resolve() / "assets"
    media_root = assets / "media"
    audit_root = here / "audit" / "media"
    prefix = ARCHIVE_ROOT

    with zipfile.ZipFile(args.archive) as archive:
        archive_entries = len(archive.infolist())
        infos: Dict[str, zipfile.ZipInfo] = {}
        for info in archive.infolist():
            if info.filename in infos:
                raise ValueError("duplicate archive member name: %s" % info.filename)
            infos[info.filename] = info
        if len(archive.infolist()) != 1798:
            print("NOTE: archive entry count is %d (expected package audit count 1798)" % len(archive.infolist()), file=sys.stderr)
        rows = read_index(archive, prefix)
        game_player_metadata = read_game_player_metadata(archive, prefix)
        game_team_rows = game_teams(archive, prefix) if args.real_teams_json else []
        selected: List[dict] = []
        total = 0
        for row in rows:
            if row.get("status") != "exported" or not row.get("png_file"):
                continue
            if row.get("kind") not in KIND_MAP:
                raise ValueError("unknown image kind %r" % row.get("kind"))
            relative = safe_member_path(row["png_file"])
            member = prefix + "/" + relative
            info = infos.get(member)
            if info is None or info.is_dir():
                raise ValueError("indexed PNG is missing from archive: %s" % member)
            if info.file_size <= 0 or info.file_size > MAX_MEMBER_BYTES:
                raise ValueError("indexed PNG exceeds per-file size limit: %s (%d)" % (member, info.file_size))
            total += info.file_size
            if total > MAX_TOTAL_BYTES:
                raise ValueError("indexed PNG total exceeds extraction limit")
            # Check the archive's Unix mode and reject symlink entries.
            mode = (info.external_attr >> 16) & 0xFFFF
            if mode and (mode & 0o170000) == 0o120000:
                raise ValueError("refusing symlink archive entry: %s" % member)
            row = dict(row)
            row["_relative"] = relative
            row["_member"] = member
            selected.append(row)

        listed_pngs = [name for name in infos if name.startswith(prefix + "/images/png/") and name.lower().endswith(".png")]
        indexed_pngs = {row["_member"] for row in selected}
        if indexed_pngs != set(listed_pngs):
            extra = sorted(set(listed_pngs) - indexed_pngs)[:5]
            missing = sorted(indexed_pngs - set(listed_pngs))[:5]
            raise ValueError("PNG archive set differs from exported index; unindexed=%r missing=%r" % (extra, missing))

        manifest_rows: List[dict] = []
        js_index = {"player": {}, "team": {}, "league": {}, "kit": {}}
        player_rows: List[dict] = []
        kind_counts = Counter()
        dimensions = Counter()
        unique_written = set()
        for row in selected:
            media_kind = KIND_MAP[row["kind"]]
            object_id = str(row["object_id"])
            relative = row["_relative"].removeprefix("images/png/")
            destination = ensure_under(media_root, relative)
            raw = archive.read(row["_member"])
            if len(raw) != infos[row["_member"]].file_size:
                raise ValueError("short read from archive member: %s" % row["_member"])
            width, height = png_info(raw)
            sha256 = hashlib.sha256(raw).hexdigest()
            if destination.exists():
                if hashlib.sha256(destination.read_bytes()).hexdigest() != sha256:
                    if not args.force:
                        raise FileExistsError("existing media differs: %s (use --force)" % destination)
                    write_generated(destination, raw, True)
            else:
                write_generated(destination, raw, False)
            unique_written.add(destination)
            web_path = "assets/media/" + relative.replace("\\", "/")
            kind_counts[media_kind] += 1
            dimensions[(width, height)] += 1
            manifest_rows.append({
                "kind": media_kind, "object_id": object_id,
                "source_png": row["_relative"], "asset_path": relative.replace("\\", "/"),
                "width": width, "height": height, "bytes": len(raw), "sha256": sha256,
            })
            if media_kind == "player":
                js_index["player"][object_id] = web_path
                source_player = game_player_metadata.get(object_id, {})
                player_rows.append({
                    "game_player_id": object_id, "name": row.get("player_name", ""),
                    "team_id": source_player.get("teamid", row.get("teamid", "")),
                    "team_name": source_player.get("team_name", row.get("team_name", "")),
                })
            elif media_kind == "team":
                # The crest/ folder is the full 256px variant; crest16x16/32x32/50x50
                # are compact variants and must not replace the default full-size URL.
                if relative.startswith("crest/dark/") or relative.startswith("crest/light/"):
                    theme = "light" if relative.startswith("crest/light/") else "dark"
                    target = js_index["team"].setdefault(object_id, {})
                    target[theme] = web_path
            elif media_kind == "league":
                key = object_id
                target = js_index["league"].setdefault(key, {})
                if "512x512" in relative and "/dark/" in ("/" + relative):
                    target["dark"] = web_path
                elif "512x512" in relative and "/light/" in ("/" + relative):
                    target["light"] = web_path
                elif "fallback" not in target:
                    target["fallback"] = web_path
            elif media_kind == "kit":
                key = object_id
                target = js_index["kit"].setdefault(key, {})
                basename = Path(relative).stem
                target[basename] = web_path
                if basename.startswith("j0_") and basename.endswith("_0"):
                    target["default"] = web_path
                elif "default" not in target:
                    target["default"] = web_path

        # Every crest index row has two theme variants. Prefer the light artwork on
        # the portal's light surfaces while preserving dark artwork for explicit requests.
        for key, value in list(js_index["team"].items()):
            if isinstance(value, str):
                js_index["team"][key] = {"default": value}
            elif "default" not in value:
                value["default"] = value.get("light") or value.get("dark") or next(iter(value.values()))
        for key, value in list(js_index["league"].items()):
            if isinstance(value, str):
                js_index["league"][key] = {"default": value}
            elif "default" not in value:
                value["default"] = value.get("light") or value.get("dark") or value.get("fallback") or next(iter(value.values()))
        for key, value in list(js_index["kit"].items()):
            # Also permit exact kit keys such as j0_1_0 in url("kit", id).
            for asset_key, asset_url in list(value.items()):
                if asset_key != "default":
                    js_index["kit"].setdefault(asset_key, {"default": asset_url})

    index_bytes = (
        "/* Generated from image_link_index.csv; do not hand-edit. */\n"
        "(function (global) {\n  'use strict';\n  global.fcMediaIndex = Object.freeze(%s);\n}(window));\n"
        % json.dumps(js_index, ensure_ascii=False, separators=(",", ":"))
    ).encode("utf-8")
    write_generated(assets / "media-index.js", index_bytes, args.force)

    manifest_path = audit_root / "extraction_manifest.csv"
    fields = ["kind", "object_id", "source_png", "asset_path", "width", "height", "bytes", "sha256"]
    out = io.StringIO(newline="")
    writer = csv.DictWriter(out, fieldnames=fields)
    writer.writeheader()
    writer.writerows(manifest_rows)
    write_generated(manifest_path, out.getvalue().encode("utf-8-sig"), args.force)

    if args.real_players_json:
        candidates = candidate_csv(args.real_players_json, player_rows)
        write_generated(audit_root / "cross_source_identity_candidates.csv", candidates, args.force)
    if args.real_teams_json:
        candidates = team_candidate_csv(args.real_teams_json, game_team_rows)
        write_generated(audit_root / "cross_source_team_candidates.csv", candidates, args.force)

    summary = {
        "archive": args.archive.name,
        "archiveEntries": archive_entries,
        "indexedRows": len(rows),
        "exportedPngs": len(selected),
        "uniqueFilesWritten": len(unique_written),
        "byKind": dict(kind_counts),
        "dimensions": {"%sx%s" % size: count for size, count in sorted(dimensions.items())},
        "sourceFilesExecuted": False,
        "luaExtractedOrExecuted": False,
        "mediaIndex": "football-portal/src/main/webapp/assets/media-index.js",
        "manifest": "audit/media/extraction_manifest.csv",
        "realIdentityMapping": "none; optional candidate report is unconfirmed",
    }
    summary_path = audit_root / "summary.json"
    write_generated(summary_path, (json.dumps(summary, ensure_ascii=False, indent=2) + "\n").encode("utf-8"), args.force)
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, zipfile.BadZipFile) as exc:
        print("extract_media: %s" % exc, file=sys.stderr)
        raise SystemExit(2)
