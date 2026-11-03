-- Simulation-only training data. Published REAL and GAME tables are never modified.
CREATE TABLE sim_training_session (
 id VARCHAR(80) NOT NULL,
 scenarioId VARCHAR(80) NOT NULL,
 lineupId VARCHAR(80) NOT NULL,
 playerId VARCHAR(80) NOT NULL,
 clubId VARCHAR(80) NOT NULL,
 status VARCHAR(20) NOT NULL,
 activeKey VARCHAR(161) NULL,
 direction VARCHAR(20) NOT NULL,
 tier VARCHAR(20) NOT NULL,
 ruleVersion VARCHAR(40) NOT NULL,
 previewHash VARCHAR(64) NOT NULL,
 baselineJson LONGTEXT NOT NULL,
 plannedJson LONGTEXT NOT NULL,
 evidenceJson LONGTEXT NOT NULL,
 actualJson LONGTEXT NULL,
 startedAt BIGINT NOT NULL,
 finishesAt BIGINT NOT NULL,
 completedAt BIGINT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY (id),
 UNIQUE KEY ux_training_active (activeKey),
 KEY ix_training_history (scenarioId,playerId,startedAt),
 CONSTRAINT fk_training_scenario FOREIGN KEY (scenarioId) REFERENCES sim_scenario (id),
 CONSTRAINT fk_training_player FOREIGN KEY (playerId) REFERENCES sim_player (id),
 CONSTRAINT fk_training_club FOREIGN KEY (clubId) REFERENCES sim_club (id)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_training_bonus (
 id VARCHAR(64) NOT NULL,
 scenarioId VARCHAR(80) NOT NULL,
 playerId VARCHAR(80) NOT NULL,
 attributeCode VARCHAR(50) NOT NULL,
 bonus DECIMAL(7,4) NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY (id),
 KEY ix_training_bonus_player (scenarioId,playerId),
 CONSTRAINT fk_training_bonus_scenario FOREIGN KEY (scenarioId) REFERENCES sim_scenario (id),
 CONSTRAINT fk_training_bonus_player FOREIGN KEY (playerId) REFERENCES sim_player (id)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
