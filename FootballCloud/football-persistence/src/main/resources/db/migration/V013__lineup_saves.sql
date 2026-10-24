-- One private simulation per lineup save. Existing simulation lineups remain available for explicit activation.
CREATE TABLE usr_lineup_save (
 lineupId VARCHAR(80) NOT NULL,
 ownerId VARCHAR(80) NOT NULL,
 scenarioId VARCHAR(80) NOT NULL,
 clubId VARCHAR(80) NOT NULL,
 teamName VARCHAR(150) NOT NULL,
 sourceType VARCHAR(12) NOT NULL,
 sourceContextId VARCHAR(120) NOT NULL,
 initialBudget DECIMAL(18,2) NOT NULL,
 clonedFrom VARCHAR(80) NULL,
 activatedFromLineupId VARCHAR(80) NULL,
 commandId VARCHAR(64) NOT NULL,
 requestHash VARCHAR(64) NOT NULL,
 archived BIT NOT NULL DEFAULT 0,
 createdAt BIGINT NOT NULL,
 updatedAt BIGINT NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY (lineupId),
 UNIQUE KEY ux_lineup_save_scenario (scenarioId),
 UNIQUE KEY ux_lineup_save_command (commandId),
 KEY ix_lineup_save_owner (ownerId,archived)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
