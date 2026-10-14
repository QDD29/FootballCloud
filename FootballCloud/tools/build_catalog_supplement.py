#!/usr/bin/env python3
"""Build and validate a bounded 2025/26 official-source catalog supplement.

The source tuples below are a manually checked extraction of minimal facts. This
script does not scrape or republish page text, images, logos, or match data.
"""

import argparse
import csv
import hashlib
import io
import json
from collections import Counter, defaultdict
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = ROOT / "data" / "catalog-supplement-v1"
OBSERVED_AT = "2026-09-25T08:17:02Z"
RIGHTS = "UNVERIFIED_MINIMAL_FACTS_ONLY_NO_MEDIA"

SOURCES = [
    ("laliga-clasico-20251026", "https://www.laliga.com/en-GB/match/temporada-2025-2026-laliga-ea-sports-real-madrid-fc-barcelona-10", "Real Madrid vs FC Barcelona - LALIGA EA SPORTS", "2025/26", "2025-10-26", "Matchday 10; lineups and minute-by-minute named participants"),
    ("realmadrid-lineup-20251026", "https://www.realmadrid.com/en-US/news/football/first-team/latest-news/once-inicial-del-real-madrid-contra-el-barcelona-26-10-2025", "Real Madrid starting line-up to face Barcelona", "2025/26", "2025-10-26", "Starting line-up; matchday 10 of LaLiga"),
    ("barcelona-squad-20251025", "https://www.fcbarcelona.com/en/football/first-team/news/4389359/squad-for-the-clsico-in-the-bernabu", "Squad for the Clásico in the Bernabéu", "2025/26", "2025-10-25", "Full 22-man squad; first clash with Real Madrid of the 2025/26 season"),
    ("bayern-dortmund-lineup-20260228", "https://fcbayern.com/en/matches/profis/bundesliga/2025-2026/borussia-dortmund-fc-bayern-muenchen-28-02-2026/lineup", "Line-ups: Dortmund vs. FC Bayern - Bundesliga 25/26", "2025/26", "2026-02-28", "Lineup Borussia Dortmund and Lineup Bayern Munich"),
    ("dortmund-numbers-20250807", "https://www.bvb.de/de/en/news/news-overview/news.html/2025/8/7/The-shirt-numbers-for-the-2025-26-season-Bellingham-to-wear-7.html", "The shirt numbers for the 2025/26 season", "2025/26", "2025-08-07", "The shirt numbers at a glance"),
    ("bayern-team-2025-26", "https://fcbayern.com/binaries/content/assets/downloads/homepage/autogrammkarten/herren/saison-2025-26/ak_saison-2025-26_team_bf.pdf?v=1762442976293", "Unser Team: Saison 2025 | 2026", "2025/26", "", "PDF roster: defenders, midfielders, attackers"),
]

TEAMS = [
    ("local:laliga:real-madrid", "Real Madrid", "local:laliga:2025-26", "laliga-clasico-20251026", "realmadrid-lineup-20251026", [
        ("thibaut-courtois", "Thibaut Courtois"), ("federico-valverde", "Federico Valverde"),
        ("jude-bellingham", "Jude Bellingham"), ("vinicius-junior", "Vinícius Júnior"),
        ("kylian-mbappe", "Kylian Mbappé"),
    ]),
    ("local:laliga:fc-barcelona", "FC Barcelona", "local:laliga:2025-26", "laliga-clasico-20251026", "barcelona-squad-20251025", [
        ("pedri", "Pedri"), ("ferran-torres", "Ferran Torres"),
        ("lamine-yamal", "Lamine Yamal"), ("frenkie-de-jong", "Frenkie de Jong"),
        ("fermin-lopez", "Fermín López"),
    ]),
    ("local:bundesliga:borussia-dortmund", "Borussia Dortmund", "local:bundesliga:2025-26", "bayern-dortmund-lineup-20260228", "dortmund-numbers-20250807", [
        ("gregor-kobel", "Gregor Kobel"), ("waldemar-anton", "Waldemar Anton"),
        ("nico-schlotterbeck", "Nico Schlotterbeck"), ("jobe-bellingham", "Jobe Bellingham"),
        ("serhou-guirassy", "Serhou Guirassy"),
    ]),
    ("local:bundesliga:fc-bayern-munich", "FC Bayern Munich", "local:bundesliga:2025-26", "bayern-dortmund-lineup-20260228", "bayern-team-2025-26", [
        ("jonathan-tah", "Jonathan Tah"), ("joshua-kimmich", "Joshua Kimmich"),
        ("harry-kane", "Harry Kane"), ("luis-diaz", "Luis Díaz"),
        ("michael-olise", "Michael Olise"),
    ]),
]

FIELDS = {
    "competitions.csv": ["sourceCompetitionId", "name", "region", "type"],
    "seasons.csv": ["sourceSeasonId", "competitionRef", "label", "startDate", "endDate"],
    "teams.csv": ["sourceTeamId", "name", "aliases", "sourceRef"],
    "players.csv": ["sourcePlayerId", "name", "position", "nationality", "sourceRef"],
    "memberships.csv": ["playerRef", "teamRef", "seasonRef", "associationType", "observedAt", "validFrom", "validTo", "evidenceRef"],
    "sources.csv": ["sourceId", "url", "title", "sourceSeason", "sourcePublishedAt", "retrievedAt", "licenseStatus", "evidenceLocation"],
}


def rows():
    result = {
        "competitions.csv": [
            ["local:laliga", "LALIGA EA SPORTS", "Spain", "DOMESTIC_LEAGUE"],
            ["local:bundesliga", "Bundesliga", "Germany", "DOMESTIC_LEAGUE"],
        ],
        "seasons.csv": [
            ["local:laliga:2025-26", "local:laliga", "2025/26", "", ""],
            ["local:bundesliga:2025-26", "local:bundesliga", "2025/26", "", ""],
        ],
        "teams.csv": [],
        "players.csv": [],
        "memberships.csv": [],
        "sources.csv": [[sid, url, title, season, published, OBSERVED_AT, RIGHTS, location]
                        for sid, url, title, season, published, location in SOURCES],
    }
    for team_id, team_name, season_id, match_source, club_source, players in TEAMS:
        result["teams.csv"].append([team_id, team_name, "", match_source])
        for slug, name in players:
            player_id = "local:player:" + slug
            result["players.csv"].append([player_id, name, "", "", club_source])
            result["memberships.csv"].append([
                player_id, team_id, season_id, "SEASON_ASSOCIATION", OBSERVED_AT,
                "", "", club_source,
            ])
    return result


def csv_bytes(header, data):
    buffer = io.StringIO(newline="")
    writer = csv.writer(buffer, lineterminator="\n")
    writer.writerow(header)
    writer.writerows(data)
    return buffer.getvalue().encode("utf-8")


def manifest(file_hashes):
    return {
        "schemaVersion": "CatalogSupplementV1",
        "packageVersion": "2025-26-official-minimum-1",
        "scope": {"season": "2025/26", "competitions": ["LALIGA EA SPORTS", "Bundesliga"],
                  "minimumTeamsPerCompetition": 2, "minimumPlayersPerTeam": 5},
        "observedAt": OBSERVED_AT,
        "idPolicy": "Package-scoped local identifiers; no cross-provider identity assertion",
        "coverage": {"competitions": 2, "seasons": 2, "teams": 4, "players": 20,
                     "memberships": 20, "status": "PARTIAL",
                     "basis": "One historical league match plus dated club season/squad evidence per team"},
        "missing": ["Full league rosters", "Contract validity dates", "Fixtures beyond cited matches",
                    "Standings", "Match statistics", "Game attributes", "Media assets",
                    "Commercial/publication rights review"],
        "rightsStatus": "UNVERIFIED; minimal factual extraction only; review before public distribution",
        "files": file_hashes,
    }


def build():
    PACKAGE.mkdir(parents=True, exist_ok=True)
    hashes = {}
    for filename, data in rows().items():
        content = csv_bytes(FIELDS[filename], data)
        (PACKAGE / filename).write_bytes(content)
        hashes[filename] = {"sha256": hashlib.sha256(content).hexdigest(), "records": len(data)}
    (PACKAGE / "manifest.json").write_text(
        json.dumps(manifest(hashes), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def load_csv(filename):
    with (PACKAGE / filename).open("r", encoding="utf-8", newline="") as stream:
        reader = csv.DictReader(stream)
        assert reader.fieldnames == FIELDS[filename], f"unexpected fields: {filename}"
        return list(reader)


def validate():
    m = json.loads((PACKAGE / "manifest.json").read_text(encoding="utf-8"))
    assert m["schemaVersion"] == "CatalogSupplementV1"
    data = {}
    for filename in FIELDS:
        payload = (PACKAGE / filename).read_bytes()
        assert hashlib.sha256(payload).hexdigest() == m["files"][filename]["sha256"], filename
        data[filename] = load_csv(filename)
        assert len(data[filename]) == m["files"][filename]["records"], filename
    competitions = {r["sourceCompetitionId"] for r in data["competitions.csv"]}
    seasons = {r["sourceSeasonId"]: r["competitionRef"] for r in data["seasons.csv"]}
    teams = {r["sourceTeamId"] for r in data["teams.csv"]}
    players = {r["sourcePlayerId"] for r in data["players.csv"]}
    sources = {r["sourceId"] for r in data["sources.csv"]}
    assert len(competitions) == 2 and len(seasons) == 2 and len(teams) == 4 and len(players) == 20
    assert all(c in competitions for c in seasons.values())
    assert all(r["sourceRef"] in sources for r in data["teams.csv"] + data["players.csv"])
    assert all(r["sourceSeason"] == "2025/26" and r["licenseStatus"] == RIGHTS for r in data["sources.csv"])
    memberships = data["memberships.csv"]
    assert len(memberships) == len({(r["playerRef"], r["teamRef"], r["seasonRef"]) for r in memberships}) == 20
    per_team = Counter()
    per_competition = defaultdict(set)
    for r in memberships:
        assert r["playerRef"] in players and r["teamRef"] in teams and r["seasonRef"] in seasons
        assert r["evidenceRef"] in sources
        assert r["associationType"] == "SEASON_ASSOCIATION" and r["observedAt"] == OBSERVED_AT
        assert r["validFrom"] == r["validTo"] == ""
        per_team[r["teamRef"]] += 1
        per_competition[seasons[r["seasonRef"]]].add(r["teamRef"])
    assert all(n >= 5 for n in per_team.values()) and len(per_team) == 4
    assert all(len(per_competition[c]) >= 2 for c in competitions)
    assert m["coverage"] == manifest(m["files"])["coverage"]
    print("PASS hashes=6 schema=CatalogSupplementV1 leagues=2 teams=4 players=20 memberships=20 gate=2x2x5")
    for team, count in sorted(per_team.items()):
        print(f"  {team}: {count}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["build", "validate"])
    args = parser.parse_args()
    if args.command == "build":
        build()
    validate()
