-- Proposal only. Astra assigns migration number and checks target MySQL/JPA naming.
-- Publication IDs are immutable; no table here contains a mutable active-release pointer.
CREATE TABLE catalog_entry (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  publicId VARCHAR(90) NOT NULL, kind VARCHAR(20) NOT NULL, name VARCHAR(200) NOT NULL,
  parentId VARCHAR(180), sourceId VARCHAR(90), region VARCHAR(100), type VARCHAR(60),
  aliases VARCHAR(100), position VARCHAR(100), nationality VARCHAR(100), coverage VARCHAR(30),
  standingsApplicable BOOLEAN, startDate VARCHAR(40), endDate VARCHAR(40),
  packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL, logicalRow BIGINT NOT NULL,
  evidenceRef VARCHAR(300), parserVersion VARCHAR(50) NOT NULL,
  UNIQUE KEY uq_catalog_pub_subject (publicationId, publicId),
  KEY ix_catalog_entry_pub_kind (publicationId, kind), KEY ix_catalog_entry_parent (publicationId, parentId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE catalog_membership (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  playerId VARCHAR(90) NOT NULL, teamId VARCHAR(90) NOT NULL, seasonId VARCHAR(90) NOT NULL,
  associationType VARCHAR(40) NOT NULL, observedAt VARCHAR(40), validFrom VARCHAR(40), validTo VARCHAR(40),
  evidenceRef VARCHAR(300), packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL,
  logicalRow BIGINT NOT NULL, parserVersion VARCHAR(50) NOT NULL,
  KEY ix_catalog_member_pub_team (publicationId, teamId), KEY ix_catalog_member_pub_player (publicationId, playerId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE catalog_source (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  sourceId VARCHAR(90) NOT NULL, rawJson LONGTEXT,
  packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL, logicalRow BIGINT NOT NULL,
  parserVersion VARCHAR(50) NOT NULL,
  UNIQUE KEY uq_catalog_source (publicationId, sourceId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE real_match (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  publicId VARCHAR(90) NOT NULL, externalCode VARCHAR(60) NOT NULL,
  seasonId VARCHAR(90) NOT NULL, stageId VARCHAR(90) NOT NULL,
  homeTeamId VARCHAR(90) NOT NULL, awayTeamId VARCHAR(90) NOT NULL,
  kickoffUtc VARCHAR(40), gameweek INT, finished BOOLEAN NOT NULL, homeGoals INT, awayGoals INT, rawJson LONGTEXT,
  packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL, logicalRow BIGINT NOT NULL,
  parserVersion VARCHAR(50) NOT NULL, definitionVersion VARCHAR(50) NOT NULL,
  UNIQUE KEY uq_real_match (publicationId, publicId),
  KEY ix_real_match_pub_season (publicationId, seasonId),
  KEY ix_real_match_pub_team (publicationId, homeTeamId, awayTeamId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE real_team_match (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  matchId VARCHAR(90) NOT NULL, teamId VARCHAR(90) NOT NULL, venue VARCHAR(20) NOT NULL,
  rawJson LONGTEXT, packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL,
  logicalRow BIGINT NOT NULL, parserVersion VARCHAR(50) NOT NULL, definitionVersion VARCHAR(50) NOT NULL,
  UNIQUE KEY uq_real_team_match (publicationId, matchId, teamId),
  KEY ix_real_team_match_pub_match (publicationId, matchId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE real_player_match (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  matchId VARCHAR(90) NOT NULL, playerId VARCHAR(90) NOT NULL,
  sourceGroupingTeamId VARCHAR(90) NOT NULL, matchTeamId VARCHAR(90),
  attributionQuality VARCHAR(30) NOT NULL, fplElement VARCHAR(60),
  minutes INT, starts INT, goals INT, fplAssists INT, ownGoals INT,
  yellowCards INT, redCards INT, saves INT, fplCleanSheets INT,
  rawJson LONGTEXT, packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL,
  logicalRow BIGINT NOT NULL, parserVersion VARCHAR(50) NOT NULL, definitionVersion VARCHAR(50) NOT NULL,
  UNIQUE KEY uq_real_player_match (publicationId, matchId, playerId),
  KEY ix_real_player_match_pub_match (publicationId, matchId),
  KEY ix_real_player_match_pub_player (publicationId, playerId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE real_player_season (
  id VARCHAR(180) NOT NULL PRIMARY KEY, publicationId VARCHAR(90) NOT NULL,
  playerId VARCHAR(90) NOT NULL, sourceGroupingTeamId VARCHAR(90) NOT NULL,
  seasonId VARCHAR(90) NOT NULL, plGoals INT, plGoalAssists INT, appearances INT, timePlayed INT,
  rawJson LONGTEXT, packageHash VARCHAR(64) NOT NULL, sourcePath VARCHAR(300) NOT NULL,
  logicalRow BIGINT NOT NULL, parserVersion VARCHAR(50) NOT NULL, definitionVersion VARCHAR(50) NOT NULL,
  UNIQUE KEY uq_real_player_season (publicationId, playerId, seasonId),
  KEY ix_real_player_season_pub_player (publicationId, playerId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
