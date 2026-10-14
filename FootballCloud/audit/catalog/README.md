# CatalogSupplementV1 evidence audit

Observed 2026-09-25 08:17:02 UTC. This package is a manually checked, bounded extraction of 2025/26 association facts. Each membership means the named player was documented with that club in this season; it does **not** establish a contract start, end, or present registration. All `validFrom` and `validTo` fields are blank.

| Competition and club | Five extracted players | Historical evidence |
|---|---|---|
| LaLiga, Real Madrid | Thibaut Courtois; Federico Valverde; Jude Bellingham; Vinícius Júnior; Kylian Mbappé | [LaLiga 26 October 2025 match lineup and minute feed](https://www.laliga.com/en-GB/match/temporada-2025-2026-laliga-ea-sports-real-madrid-fc-barcelona-10), “Lineups / Real Madrid / Starters” and named minute feed; [Real Madrid starting XI announcement](https://www.realmadrid.com/en-US/news/football/first-team/latest-news/once-inicial-del-real-madrid-contra-el-barcelona-26-10-2025), dated 26 October 2025 and explicitly LaLiga matchday 10. |
| LaLiga, FC Barcelona | Pedri; Ferran Torres; Lamine Yamal; Frenkie de Jong; Fermín López | [FC Barcelona 22-man squad announcement](https://www.fcbarcelona.com/en/football/first-team/news/4389359/squad-for-the-clsico-in-the-bernabu), dated 25 October 2025, explicitly 2025/26 and La Liga; [LaLiga 26 October match feed](https://www.laliga.com/en-GB/match/temporada-2025-2026-laliga-ea-sports-real-madrid-fc-barcelona-10) confirms full names and participation. |
| Bundesliga, Borussia Dortmund | Gregor Kobel; Waldemar Anton; Nico Schlotterbeck; Jobe Bellingham; Serhou Guirassy | [BVB 2025/26 shirt-number announcement](https://www.bvb.de/de/en/news/news-overview/news.html/2025/8/7/The-shirt-numbers-for-the-2025-26-season-Bellingham-to-wear-7.html), dated 7 August 2025, “shirt numbers at a glance”; [FC Bayern 28 February 2026 Bundesliga lineup](https://fcbayern.com/en/matches/profis/bundesliga/2025-2026/borussia-dortmund-fc-bayern-muenchen-28-02-2026/lineup), “Lineup Borussia Dortmund” and bench. |
| Bundesliga, FC Bayern Munich | Jonathan Tah; Joshua Kimmich; Harry Kane; Luis Díaz; Michael Olise | [FC Bayern 2025/26 team PDF](https://fcbayern.com/binaries/content/assets/downloads/homepage/autogrammkarten/herren/saison-2025-26/ak_saison-2025-26_team_bf.pdf?v=1762442976293), “Unsere Verteidiger / Mittelfeldspieler / Angreifer”; [FC Bayern 28 February 2026 Bundesliga lineup](https://fcbayern.com/en/matches/profis/bundesliga/2025-2026/borussia-dortmund-fc-bayern-muenchen-28-02-2026/lineup), “Lineup Bayern Munich”. |

The CSV `sources.csv` records each exact URL, source season, publication date where visible, retrieval time, evidence location, and rights state. IDs are package-scoped local IDs. Blank positions and nationalities are intentional: this extraction does not assign an unverified field. The club and league pages are publicly readable, but permission to republish their page content or media has **not** been established. `licenseStatus=UNVERIFIED_MINIMAL_FACTS_ONLY_NO_MEDIA` is a review flag, not a license grant. No images, logos, article text, or match statistics are packaged. Before external public distribution, rights review remains open.

Per the revised project scope, this package is optional review material only. It is not connected to default release activation, and the 2×2×5 threshold is not a current product acceptance gate.

Build and validation:

```text
python FootballCloud/tools/build_catalog_supplement.py build
python FootballCloud/tools/build_catalog_supplement.py validate
```

The validator recomputes SHA-256 for each CSV, checks schema and references, enforces unique memberships and blank validity bounds, and requires at least two teams per competition and five players per team. The package is partial; it is not a complete league roster.
