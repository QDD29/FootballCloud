# FC26 media assets

Extracted from the read-only source package `球员球队联赛资源数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip`. The source archive was not modified. `tools/extract_media.py` reads only `image_link_index.csv`, `data/offline/pl_players_full_from_save.csv`, and indexed PNG members; it does not extract or execute Lua or other package files.

The archive has 1,798 entries and the image index has 900 rows: 886 exported PNGs and 14 rows marked missing. The exported set contains 578 standard 180×180 player portraits, 160 team crest variants, 138 kit previews, and 10 league-logo variants. Exact extracted paths, dimensions, sizes, and SHA-256 hashes are in [extraction_manifest.csv](extraction_manifest.csv); aggregate counts are in [summary.json](summary.json).

The browser assets are under `football-portal/src/main/webapp/assets/media/`. `assets/media-index.js` is generated from the package index, and `assets/media.js` exposes the synchronous `window.fcMedia` API:

```js
fcMedia.url('player', 'GAME:FC26:PLAYER:206585');
fcMedia.image('team', 'GAME:FC26:TEAM:1', 'Arsenal', 'team-crest');
```

Supported kinds are `player`, `team`, `league`, and `kit`. Namespaced GAME IDs and plain package IDs resolve to package assets. Team and league URLs default to their dark variant; pass `{theme: 'light'}` to `url` or as the fifth `image` argument for the light variant. Kit lookup by team ID chooses the package's standard `j0_<team>_0` preview when present; an exact package kit key such as `j1_1_0` is also accepted. Missing, invalid, unsupported, or REAL-namespaced IDs return `null` from `url` and an initials fallback from `image`; image load errors also replace the image with that fallback.

REAL and GAME identity stays separate. The media helper deliberately rejects `REAL:*` IDs instead of stripping their numeric tails. The only supported future REAL-image linking path is a separately reviewed explicit mapping; the candidate CSVs below are not such mappings and do not change player identity, team membership, or FC attributes.

## Cross-source candidate review

The optional candidate reports were generated from the active read-only catalog release `real-e0d4c7fb-bb97-4fa0-ae82-5ee9d03975e8` on 2026-09-25. Player candidates use only equality after Unicode compatibility decomposition, case-folding, diacritic removal, and removal of non-alphanumeric characters. This yielded 471 name candidates across the 578 portrait rows and 884 published REAL players. The REAL player DTO has no team parent in this directory response, so team affiliation is not verified; every row remains `CANDIDATE_REQUIRES_HUMAN_REVIEW`.

Team candidates use the same exact normalized-name rule and yielded 10 rows from 20 REAL teams. Different display names, package-scoped IDs, or coincident numeric tails are not treated as identity evidence. Review files:

- [cross_source_identity_candidates.csv](cross_source_identity_candidates.csv)
- [cross_source_team_candidates.csv](cross_source_team_candidates.csv)

One separately documented manual candidate is Kepa: GAME `206585` (`Kepa`, Arsenal) and REAL `REAL:PL:PLAYER:109745` (`Kepa Arrizabalaga Revuelta`, Arsenal). Because the display names differ, it is intentionally absent from the exact-name CSV; existing read-only evidence is in `audit/integration/kepa-identity-review.json`. That review also states there is no shared stable player ID, the active mapping remains `UNMATCHED_V1`, and no published game link exists. This media work creates no mapping.

No REAL/GAME identity match was created or auto-confirmed by this extraction.
