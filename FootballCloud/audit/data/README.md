# Data audit, 2026-09-25

Run from `D:\云服务工程项目`:

```powershell
python FootballCloud/tools/audit_data.py
```

Final command exit code: **0**. The first run returned **1** because the report serializer received tuple map keys; the script was corrected and rerun. The final JSON is [`report.json`](report.json). It includes package and per-file SHA-256 hashes, CSV headers and row counts, key joins, team mapping, missing values, all 303 anomalous R2 row locations, FC direct attribute ranges, asset status, manifest verification, and ZIP safety checks. The script reads ZIP members in memory; it extracts and executes none.

Observed real package: 43 files (42 CSV, 1 README), with all extracted file hashes matching the ZIP. R1 has 380 distinct completed matches; R2 has 29,747 rows and 841 player codes; R3 has 760 rows, exactly two participants per match; R4 has 665 distinct player IDs. R1 team IDs and R3/R2 team IDs form a one-to-one 20-club mapping through match code and Home/Away. R2 contains 303 rows for 25 players whose `team_code` is not a participant in that match; 135 rows have positive minutes. Preserve their player statistics while marking match-team attribution pending review. R3 varies from 181–188 columns and R4 from 127–134; parse by header.

Observed FC package: ZIP SHA-256 `15d2d2a92a2976786c3bb11cd668c988ad763da5b096ad9427bef9bde94017ce`; 1,798 entries; no path traversal or size-limit violations. The player table has 546 rows and 149 fields, 20 teams and a matching 546-player runtime roster. Runtime statistics contain 1,967 rows across eight competition objects. For `compobjid=821`, 602 rows cover 587 players; 41 lack the full player-attribute row and 15 have two team-stat rows. The image index has 900 targets: 886 exported and 14 missing. All 1,797 manifest member hashes and sizes match. The package does not establish complete non-PL club or player catalogs.

Import observations should carry `sourceId`, package hash, relative file path, logical CSV row, scoped external key, parser and definition versions, original value, normalized value, quality state, and publication ID. Keep REAL and GAME namespaces separate. Use `R1.code = R2.fixture_code = R3.matchId`; map `R1.team_h/team_a` to `R3.team_id` through Home/Away. Use R2 `player_code` with R4 `playerId` only as documented and verified; preserve FPL `element` separately. FC `playerid` needs evidence-backed identity matching. Do not reinterpret FPL BPS/value/assists as real ratings/fees/PL assists, or FC ratings as real statistics.

QA correction: R4 count fields use integral decimal text such as `1.0`. The first report accidentally skipped these in its cross-source totals. The script now requires exact integral values and reports R4 goals **996** and PL assists **685**. The Java importer applies the same exact conversion, preserving empty strings as null. Both R2 source grouping and R4 season association are retained as distinct observations, including conflicts.

Validation log: `python FootballCloud/tools/audit_data.py` exit **0** after the correction; Java 8 `javac` for owned ingestion, persistence, and service classes exit **0**; JUnitCore tests, including real supplied-package in-memory import and catalog manifest import, exit **0**. A scoped Maven test attempt exited **1** because this worker's sandbox could not write shared `target/` files; the root agent separately ran Maven tests. `RealApiIT` is **NOT_RUN** against HTTP because no deployed base URL was supplied. No MySQL or container integration is claimed here.
