-- V001: initial Football Cloud schema. Apply only to a new dedicated schema.
SET NAMES utf8mb4;
CREATE TABLE `catalog_entry` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `publicId` VARCHAR(90) NOT NULL,
  `kind` VARCHAR(20) NOT NULL,
  `name` VARCHAR(200) NOT NULL,
  `parentId` VARCHAR(180) NULL,
  `sourceId` VARCHAR(90) NULL,
  `region` VARCHAR(100) NULL,
  `type` VARCHAR(60) NULL,
  `aliases` VARCHAR(100) NULL,
  `position` VARCHAR(100) NULL,
  `nationality` VARCHAR(100) NULL,
  `coverage` VARCHAR(30) NULL,
  `standingsApplicable` BIT NULL,
  `startDate` VARCHAR(40) NULL,
  `endDate` VARCHAR(40) NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `evidenceRef` VARCHAR(300) NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_catalog_entry_pub_kind` (`publicationId`,`kind`),
  KEY `ix_catalog_entry_parent` (`publicationId`,`parentId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `catalog_membership` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `playerId` VARCHAR(90) NOT NULL,
  `teamId` VARCHAR(90) NOT NULL,
  `seasonId` VARCHAR(90) NOT NULL,
  `associationType` VARCHAR(40) NOT NULL,
  `observedAt` VARCHAR(40) NULL,
  `validFrom` VARCHAR(40) NULL,
  `validTo` VARCHAR(40) NULL,
  `evidenceRef` VARCHAR(300) NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_catalog_member_pub_team` (`publicationId`,`teamId`),
  KEY `ix_catalog_member_pub_player` (`publicationId`,`playerId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `catalog_source` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `sourceId` VARCHAR(90) NOT NULL,
  `rawJson` LONGTEXT NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_attribute_definition` (
  `definition_id` VARCHAR(150) NOT NULL,
  `dictionary_version` VARCHAR(40) NOT NULL,
  `raw_code` VARCHAR(100) NOT NULL,
  `display_name` VARCHAR(160) NOT NULL,
  `attribute_group` VARCHAR(50) NULL,
  `value_type` VARCHAR(30) NOT NULL,
  `unit` VARCHAR(40) NULL,
  `applies_to` VARCHAR(30) NOT NULL,
  `interpretation_status` VARCHAR(20) NOT NULL,
  `interpretation_evidence` VARCHAR(300) NULL,
  PRIMARY KEY (`definition_id`),
  UNIQUE KEY (`dictionary_version`,`raw_code`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_attribute_value` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `snapshot_id` VARCHAR(120) NOT NULL,
  `game_player_id` VARCHAR(80) NOT NULL,
  `definition_id` VARCHAR(150) NOT NULL,
  `raw_value` VARCHAR(2000) NULL,
  `numeric_value` DECIMAL(16,4) NULL,
  `quality` VARCHAR(30) NOT NULL,
  `source_path` VARCHAR(500) NOT NULL,
  `source_row_number` INT NOT NULL,
  `rule_version` VARCHAR(40) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`snapshot_id`,`game_player_id`,`definition_id`),
  KEY (`snapshot_id`,`definition_id`,`numeric_value`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_player` (
  `game_player_id` VARCHAR(80) NOT NULL,
  `source_player_id` VARCHAR(30) NOT NULL,
  `display_name` VARCHAR(240) NOT NULL,
  PRIMARY KEY (`game_player_id`),
  UNIQUE KEY (`source_player_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_player_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `snapshot_id` VARCHAR(120) NOT NULL,
  `game_player_id` VARCHAR(80) NOT NULL,
  `raw_json` LONGTEXT NOT NULL,
  `source_path` VARCHAR(500) NOT NULL,
  `source_row_number` INT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`snapshot_id`,`game_player_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_roster_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `snapshot_id` VARCHAR(120) NOT NULL,
  `game_player_id` VARCHAR(80) NOT NULL,
  `game_team_id` VARCHAR(80) NOT NULL,
  `game_date` VARCHAR(10) NOT NULL,
  `raw_json` LONGTEXT NOT NULL,
  `source_path` VARCHAR(500) NOT NULL,
  `source_row_number` INT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`snapshot_id`,`game_player_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_snapshot` (
  `snapshot_id` VARCHAR(120) NOT NULL,
  `package_hash` VARCHAR(64) NOT NULL,
  `product` VARCHAR(20) NOT NULL,
  `game_date` VARCHAR(10) NOT NULL,
  `export_batch` VARCHAR(40) NOT NULL,
  `game_build` VARCHAR(80) NULL,
  `dictionary_version` VARCHAR(40) NOT NULL,
  `imported_at` VARCHAR(30) NOT NULL,
  `player_count` INT NOT NULL,
  `team_count` INT NOT NULL,
  `status` VARCHAR(20) NOT NULL,
  PRIMARY KEY (`snapshot_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_team` (
  `game_team_id` VARCHAR(80) NOT NULL,
  `source_team_id` VARCHAR(30) NOT NULL,
  `display_name` VARCHAR(240) NOT NULL,
  PRIMARY KEY (`game_team_id`),
  UNIQUE KEY (`source_team_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `game_team_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `snapshot_id` VARCHAR(120) NOT NULL,
  `game_team_id` VARCHAR(80) NOT NULL,
  `raw_json` LONGTEXT NOT NULL,
  `source_path` VARCHAR(500) NOT NULL,
  `source_row_number` INT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`snapshot_id`,`game_team_id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `player_identity_match` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `game_player_id` VARCHAR(80) NOT NULL,
  `real_player_id` VARCHAR(80) NOT NULL,
  `status` VARCHAR(20) NOT NULL,
  `evidence` VARCHAR(1000) NULL,
  `reviewer_id` VARCHAR(80) NULL,
  `mapping_version` VARCHAR(100) NOT NULL,
  `reviewed_at` VARCHAR(30) NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  KEY (`game_player_id`,`status`),
  KEY (`real_player_id`,`status`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `usr_audit_event` (
  `id` VARCHAR(80) NOT NULL,
  `actorId` VARCHAR(80) NULL,
  `operation` VARCHAR(120) NULL,
  `objectId` VARCHAR(200) NULL,
  `requestId` VARCHAR(80) NULL,
  `recordedAt` BIGINT NOT NULL,
  `result` VARCHAR(24) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `usr_account` (
  `id` VARCHAR(80) NOT NULL,
  `username` VARCHAR(80) NOT NULL,
  `passwordHash` VARCHAR(300) NOT NULL,
  `role` VARCHAR(24) NOT NULL,
  `active` BIT NOT NULL,
  `mustChangePassword` BIT NOT NULL,
  `failedAttempts` INT NOT NULL,
  `lockedUntil` BIGINT NOT NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`username`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `usr_session` (
  `tokenHash` VARCHAR(64) NOT NULL,
  `userId` VARCHAR(80) NOT NULL,
  `expiresAt` BIGINT NOT NULL,
  `revoked` BIT NOT NULL,
  PRIMARY KEY (`tokenHash`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `usr_workspace_member` (
  `id` VARCHAR(180) NOT NULL,
  `workspaceId` VARCHAR(80) NOT NULL,
  `userId` VARCHAR(80) NOT NULL,
  `role` VARCHAR(20) NOT NULL,
  `active` BIT NOT NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `usr_favorite` (
  `id` VARCHAR(80) NOT NULL,
  `ownerId` VARCHAR(80) NOT NULL,
  `type` VARCHAR(20) NOT NULL,
  `subjectId` VARCHAR(160) NOT NULL,
  `dataVersion` VARCHAR(120) NOT NULL,
  `createdAt` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`ownerId`,`type`,`subjectId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `usr_lineup` (
  `id` VARCHAR(80) NOT NULL,
  `ownerId` VARCHAR(80) NOT NULL,
  `workspaceId` VARCHAR(80) NOT NULL,
  `name` VARCHAR(150) NOT NULL,
  `contextType` VARCHAR(12) NOT NULL,
  `contextId` VARCHAR(120) NOT NULL,
  `actingClub` VARCHAR(80) NULL,
  `formation` VARCHAR(15) NOT NULL,
  `slotsJson` LONGTEXT NULL,
  `note` VARCHAR(1000) NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `meta_active_release` (
  `id` VARCHAR(20) NOT NULL,
  `releaseId` VARCHAR(80) NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `meta_import_batch` (
  `id` VARCHAR(80) NOT NULL,
  `importKey` VARCHAR(64) NOT NULL,
  `artifactId` VARCHAR(80) NOT NULL,
  `type` VARCHAR(20) NOT NULL,
  `status` VARCHAR(20) NOT NULL,
  `dataVersion` VARCHAR(80) NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  `ruleVersion` VARCHAR(50) NOT NULL,
  `countsJson` LONGTEXT NULL,
  `errorMessage` VARCHAR(1000) NULL,
  `createdAt` BIGINT NOT NULL,
  `finishedAt` BIGINT NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`importKey`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `meta_release` (
  `id` VARCHAR(80) NOT NULL,
  `realPublicationId` VARCHAR(80) NULL,
  `catalogPublicationId` VARCHAR(80) NULL,
  `gameSnapshotId` VARCHAR(80) NULL,
  `identityMappingVersion` VARCHAR(80) NULL,
  `createdBy` VARCHAR(80) NOT NULL,
  `createdAt` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `meta_release_receipt` (
  `id` VARCHAR(64) NOT NULL,
  `requestHash` VARCHAR(64) NOT NULL,
  `resultJson` LONGTEXT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `meta_artifact` (
  `id` VARCHAR(80) NOT NULL,
  `type` VARCHAR(20) NOT NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `localPath` VARCHAR(1000) NOT NULL,
  `name` VARCHAR(100) NULL,
  `size` BIGINT NOT NULL,
  `createdAt` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `meta_validation_issue` (
  `id` VARCHAR(80) NOT NULL,
  `batchId` VARCHAR(80) NOT NULL,
  `code` VARCHAR(50) NOT NULL,
  `detail` VARCHAR(1000) NULL,
  `evidence` VARCHAR(1000) NULL,
  `decision` VARCHAR(1000) NULL,
  `reviewer` VARCHAR(1000) NULL,
  `status` VARCHAR(30) NOT NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `real_match` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `publicId` VARCHAR(90) NOT NULL,
  `externalCode` VARCHAR(60) NOT NULL,
  `seasonId` VARCHAR(90) NOT NULL,
  `stageId` VARCHAR(90) NOT NULL,
  `homeTeamId` VARCHAR(90) NOT NULL,
  `awayTeamId` VARCHAR(90) NOT NULL,
  `kickoffUtc` VARCHAR(40) NULL,
  `gameweek` INT NULL,
  `finished` BIT NOT NULL,
  `homeGoals` INT NULL,
  `awayGoals` INT NULL,
  `rawJson` LONGTEXT NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  `definitionVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_real_match_pub_season` (`publicationId`,`seasonId`),
  KEY `ix_real_match_pub_team` (`publicationId`,`homeTeamId`,`awayTeamId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `real_player_match` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `matchId` VARCHAR(90) NOT NULL,
  `playerId` VARCHAR(90) NOT NULL,
  `sourceGroupingTeamId` VARCHAR(90) NOT NULL,
  `matchTeamId` VARCHAR(90) NULL,
  `attributionQuality` VARCHAR(30) NOT NULL,
  `fplElement` VARCHAR(60) NULL,
  `minutes` INT NULL,
  `starts` INT NULL,
  `goals` INT NULL,
  `fplAssists` INT NULL,
  `ownGoals` INT NULL,
  `yellowCards` INT NULL,
  `redCards` INT NULL,
  `saves` INT NULL,
  `fplCleanSheets` INT NULL,
  `rawJson` LONGTEXT NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  `definitionVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_real_player_match_pub_match` (`publicationId`,`matchId`),
  KEY `ix_real_player_match_pub_player` (`publicationId`,`playerId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `real_player_season` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `playerId` VARCHAR(90) NOT NULL,
  `sourceGroupingTeamId` VARCHAR(90) NOT NULL,
  `seasonId` VARCHAR(90) NOT NULL,
  `plGoals` INT NULL,
  `plGoalAssists` INT NULL,
  `appearances` INT NULL,
  `timePlayed` INT NULL,
  `rawJson` LONGTEXT NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  `definitionVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_real_player_season_pub_player` (`publicationId`,`playerId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `real_team_match` (
  `id` VARCHAR(180) NOT NULL,
  `publicationId` VARCHAR(90) NOT NULL,
  `matchId` VARCHAR(90) NOT NULL,
  `teamId` VARCHAR(90) NOT NULL,
  `venue` VARCHAR(20) NOT NULL,
  `rawJson` LONGTEXT NULL,
  `packageHash` VARCHAR(64) NOT NULL,
  `sourcePath` VARCHAR(300) NOT NULL,
  `logicalRow` BIGINT NOT NULL,
  `parserVersion` VARCHAR(50) NOT NULL,
  `definitionVersion` VARCHAR(50) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_real_team_match_pub_match` (`publicationId`,`matchId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_club_manager` (
  `id` VARCHAR(180) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `clubId` VARCHAR(80) NOT NULL,
  `userId` VARCHAR(80) NOT NULL,
  `active` BIT NOT NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_command_receipt` (
  `id` VARCHAR(64) NOT NULL,
  `actorId` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `commandType` VARCHAR(80) NOT NULL,
  `idempotencyKey` VARCHAR(80) NOT NULL,
  `requestHash` VARCHAR(64) NOT NULL,
  `responseJson` LONGTEXT NULL,
  `responseStatus` INT NOT NULL,
  `recordedAt` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_loan` (
  `id` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `playerId` VARCHAR(80) NOT NULL,
  `transferId` VARCHAR(80) NOT NULL,
  `ownerClub` VARCHAR(80) NOT NULL,
  `borrowerClub` VARCHAR(80) NOT NULL,
  `startsAt` BIGINT NOT NULL,
  `endsAt` BIGINT NOT NULL,
  `returnedAt` BIGINT NULL,
  `status` VARCHAR(20) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_membership_history` (
  `id` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `playerId` VARCHAR(80) NOT NULL,
  `owningClub` VARCHAR(80) NULL,
  `playingClub` VARCHAR(80) NULL,
  `transferRef` VARCHAR(80) NULL,
  `validFrom` BIGINT NOT NULL,
  `validTo` BIGINT NULL,
  `reason` VARCHAR(30) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_registration` (
  `playerId` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `owningClub` VARCHAR(80) NULL,
  `playingClub` VARCHAR(80) NULL,
  `activeLoanId` VARCHAR(80) NULL,
  `reservedOfferId` VARCHAR(80) NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`playerId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_scenario` (
  `id` VARCHAR(80) NOT NULL,
  `workspaceId` VARCHAR(80) NOT NULL,
  `ownerId` VARCHAR(80) NOT NULL,
  `name` VARCHAR(150) NOT NULL,
  `catalogPublicationId` VARCHAR(80) NOT NULL,
  `gameSnapshotId` VARCHAR(80) NULL,
  `identityMappingVersion` VARCHAR(80) NOT NULL,
  `simulationClock` BIGINT NOT NULL,
  `version` BIGINT NOT NULL,
  `ruleVersion` VARCHAR(20) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_shortlist` (
  `id` VARCHAR(180) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `actingClub` VARCHAR(80) NOT NULL,
  `playerId` VARCHAR(80) NOT NULL,
  `note` VARCHAR(1000) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_club` (
  `id` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `sourceTeamId` VARCHAR(160) NOT NULL,
  `name` VARCHAR(160) NOT NULL,
  `leagueId` VARCHAR(120) NULL,
  `seasonId` VARCHAR(120) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_player` (
  `id` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `subjectRef` VARCHAR(160) NOT NULL,
  `identityKey` VARCHAR(160) NOT NULL,
  `displayName` VARCHAR(160) NOT NULL,
  `originType` VARCHAR(12) NOT NULL,
  `evidenceRef` VARCHAR(1000) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_transfer` (
  `id` VARCHAR(80) NOT NULL,
  `offerId` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `playerId` VARCHAR(80) NOT NULL,
  `fromClub` VARCHAR(80) NOT NULL,
  `toClub` VARCHAR(80) NOT NULL,
  `fromLeague` VARCHAR(120) NULL,
  `toLeague` VARCHAR(120) NULL,
  `type` VARCHAR(20) NOT NULL,
  `fee` DECIMAL(18,2) NULL,
  `currency` VARCHAR(3) NULL,
  `completedAt` BIGINT NOT NULL,
  `recordedAt` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY (`offerId`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_event` (
  `id` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `offerId` VARCHAR(80) NULL,
  `transferId` VARCHAR(80) NULL,
  `playerId` VARCHAR(80) NULL,
  `actorId` VARCHAR(80) NULL,
  `actingClub` VARCHAR(80) NULL,
  `requestId` VARCHAR(80) NULL,
  `beforeState` VARCHAR(30) NULL,
  `afterState` VARCHAR(30) NULL,
  `operation` VARCHAR(30) NULL,
  `reason` VARCHAR(1000) NULL,
  `simulationTime` BIGINT NOT NULL,
  `recordedAt` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sim_offer` (
  `id` VARCHAR(80) NOT NULL,
  `scenarioId` VARCHAR(80) NOT NULL,
  `playerId` VARCHAR(80) NOT NULL,
  `fromClub` VARCHAR(80) NOT NULL,
  `toClub` VARCHAR(80) NOT NULL,
  `type` VARCHAR(20) NOT NULL,
  `status` VARCHAR(20) NOT NULL,
  `fee` DECIMAL(18,2) NULL,
  `currency` VARCHAR(3) NULL,
  `expiresAt` BIGINT NOT NULL,
  `loanEndAt` BIGINT NULL,
  `version` BIGINT NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO meta_active_release (id,releaseId,version) VALUES ('active',NULL,0);
