-- Explicit simulation declarations, with provenance, enable free-agent and release-clause flows.
CREATE TABLE sim_player_profile (
 playerId VARCHAR(80) NOT NULL PRIMARY KEY,
 scenarioId VARCHAR(80) NOT NULL,
 contractStatus VARCHAR(20) NOT NULL,
 age INT NULL,
 annualSalary DECIMAL(18,2) NULL,
 simulatedValue DECIMAL(18,2) NULL,
 releaseClauseAmount DECIMAL(18,2) NULL,
 source VARCHAR(20) NOT NULL,
 reason VARCHAR(1000) NULL,
 updatedAt BIGINT NOT NULL,
 version BIGINT NOT NULL,
 KEY ix_sim_profile_scenario (scenarioId,contractStatus)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
ALTER TABLE sim_offer_terms ADD COLUMN useReleaseClause BIT NOT NULL DEFAULT 0;
ALTER TABLE sim_offer_terms ADD COLUMN releaseClauseSnapshot DECIMAL(18,2) NULL;
