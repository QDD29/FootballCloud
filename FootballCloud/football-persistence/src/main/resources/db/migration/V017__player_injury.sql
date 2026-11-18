-- Simulation-only injury / recovery state for one personal lineup save.
-- Published REAL and GAME tables are never modified; injuries never decide real availability.
CREATE TABLE sim_injury (
 id VARCHAR(80) NOT NULL,
 scenarioId VARCHAR(80) NOT NULL,
 lineupId VARCHAR(80) NOT NULL,
 playerId VARCHAR(80) NOT NULL,
 clubId VARCHAR(80) NOT NULL,
 tier VARCHAR(20) NOT NULL,
 status VARCHAR(20) NOT NULL,
 startsAt BIGINT NOT NULL,
 finishesAt BIGINT NOT NULL,
 completedAt BIGINT NULL,
 createdBy VARCHAR(80) NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY (id),
 UNIQUE KEY ux_injury_lineup_player (lineupId, playerId),
 KEY ix_injury_lineup (lineupId, finishesAt),
 CONSTRAINT fk_injury_scenario FOREIGN KEY (scenarioId) REFERENCES sim_scenario (id),
 CONSTRAINT fk_injury_club FOREIGN KEY (clubId) REFERENCES sim_club (id)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
