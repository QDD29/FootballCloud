ALTER TABLE sim_membership_history ADD COLUMN initializationEvidence VARCHAR(1000) NULL;
CREATE UNIQUE INDEX uk_sim_player_identity ON sim_player(scenarioId, identityKey);
