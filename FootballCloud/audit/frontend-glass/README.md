# Premier glass frontend verification · 2026-09-25

Implemented in the existing Java portal with local CSS, vanilla JavaScript and SVG charts. No external frontend runtime or generated portraits are required. All player/club/league bitmap assets come from the supplied FC26 ZIP; extraction leaves the ZIP unchanged.

## Scope and evidence

- Shared light lavender/Premier purple glass theme and floating desktop navigation.
- REAL home, fixture list/calendar, standings, team and player directories/details; separate PL/FPL source metrics retained.
- FC standard headshots, radar, six direct attribute bars, attribute distribution, 2–3 person comparison, full interpreted attribute table.
- Personal/simulation media resolve explicit original entity IDs. No business identity mapping or player attributes are inferred from image aliases.
- 886 extracted PNGs. Image index has 578 standard player headshots. REAL display-only mapping covers 516/884 players and all 20 Premier League clubs. Remaining 368 REAL entries use neutral initials until reliable asset links are available. Some are historical/youth entries absent from the supplied image roster.
- Reference images actually opened: selected `design/premier-glass-fusion-v1` concepts and original ZIP headshot/colored crest samples. Generated concept portraits are not used as production player assets.

## Actual validation

- `tools/build.ps1 -Goal verify -RealData`: succeeded after retrying outside the restricted sandbox; the first attempt could not write existing target files and is not counted as a pass.
- Subsequent frontend-only changes: every frontend JS passed `node --check`; `tools/build.ps1 -Goal package -SkipTests` succeeded. The latter is packaging evidence, not an additional test run.
- Portal-only deployment backs up the previous WAR and expanded directory and restarts only project Tomcat. WildFly, MySQL and the independent 8098 acceptance environment remain unchanged.
- Desktop browser viewport 1440×1000: actually viewed home, Liverpool/Bournemouth match detail, Arsenal squad, Saka REAL profile, Kepa FC radar/bar/distribution, 2- and 3-player comparison, month calendar and personal guest screen.
- Actual actions: searched Kepa (one result), preserved selected Kepa across another filter, compared Kepa/Milner/Heaton, switched to 34 interpreted attributes, opened Arsenal's 36-member squad and Saka's PL/FPL metrics, switched Saka to recent appearance bars, opened match calendar, selected a lineup player without saving, followed guest login entry.
- Image dimensions/fit checked in rendered DOM. Fixed full-card headshot cropping and switched to the original light-background red Liverpool crest and purple PL logo. Home's 16 rendered images were loaded successfully, and desktop page width did not overflow.
- Browser console error list was empty when inspected. Screenshots were actually viewed in the tool session; no exported screenshot files are claimed.
- Details now invalidate pending requests when switching pages, opening another entity or changing release. API failure and successful empty data are distinguished on home cards.

## Limits

This iteration does not rerun authenticated transfers, data publication, account permissions or restart recovery business scenarios. Previous integration reports keep their original timestamps and scope. Mobile layouts are outside this desktop redesign request. The image display map does not change the existing UNMATCHED_V1 business identity state.

`deployment-verification.json` records source/WAR/deployed static-byte consistency, health response and actual Surefire totals.
