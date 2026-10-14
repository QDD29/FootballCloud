-- GAME-02 proposal only. Root assigns migration number and executes after review.
-- FC26 data remains independent from REAL and SIMULATION tables.
CREATE TABLE game_snapshot (
 snapshot_id VARCHAR(120) PRIMARY KEY, package_hash CHAR(64) NOT NULL,
 product VARCHAR(20) NOT NULL, game_date CHAR(10) NOT NULL,
 export_batch VARCHAR(40) NOT NULL, game_build VARCHAR(80) NULL,
 dictionary_version VARCHAR(40) NOT NULL, imported_at VARCHAR(30) NOT NULL,
 player_count INT NOT NULL, team_count INT NOT NULL, status VARCHAR(20) NOT NULL
);
CREATE TABLE game_player (
 game_player_id VARCHAR(80) PRIMARY KEY, source_player_id VARCHAR(30) NOT NULL UNIQUE,
 display_name VARCHAR(240) NOT NULL
);
CREATE TABLE game_team (
 game_team_id VARCHAR(80) PRIMARY KEY, source_team_id VARCHAR(30) NOT NULL UNIQUE,
 display_name VARCHAR(240) NOT NULL
);
CREATE TABLE game_player_snapshot (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, snapshot_id VARCHAR(120) NOT NULL,
 game_player_id VARCHAR(80) NOT NULL, raw_json LONGTEXT NOT NULL,
 source_path VARCHAR(500) NOT NULL, source_row_number INT NOT NULL,
 UNIQUE(snapshot_id,game_player_id),
 FOREIGN KEY(snapshot_id) REFERENCES game_snapshot(snapshot_id),
 FOREIGN KEY(game_player_id) REFERENCES game_player(game_player_id)
);
CREATE TABLE game_team_snapshot (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, snapshot_id VARCHAR(120) NOT NULL,
 game_team_id VARCHAR(80) NOT NULL, raw_json LONGTEXT NOT NULL,
 source_path VARCHAR(500) NOT NULL, source_row_number INT NOT NULL,
 UNIQUE(snapshot_id,game_team_id),
 FOREIGN KEY(snapshot_id) REFERENCES game_snapshot(snapshot_id),
 FOREIGN KEY(game_team_id) REFERENCES game_team(game_team_id)
);
CREATE TABLE game_roster_snapshot (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, snapshot_id VARCHAR(120) NOT NULL,
 game_player_id VARCHAR(80) NOT NULL, game_team_id VARCHAR(80) NOT NULL,
 game_date CHAR(10) NOT NULL, raw_json LONGTEXT NOT NULL, source_path VARCHAR(500) NOT NULL,
 source_row_number INT NOT NULL, UNIQUE(snapshot_id,game_player_id),
 FOREIGN KEY(snapshot_id) REFERENCES game_snapshot(snapshot_id),
 FOREIGN KEY(game_player_id) REFERENCES game_player(game_player_id),
 FOREIGN KEY(game_team_id) REFERENCES game_team(game_team_id)
);
CREATE TABLE game_attribute_definition (
 definition_id VARCHAR(150) PRIMARY KEY, dictionary_version VARCHAR(40) NOT NULL,
 raw_code VARCHAR(100) NOT NULL, display_name VARCHAR(160) NOT NULL,
 attribute_group VARCHAR(50) NULL, value_type VARCHAR(30) NOT NULL,
 unit VARCHAR(40) NULL, applies_to VARCHAR(30) NOT NULL,
 interpretation_status VARCHAR(20) NOT NULL, interpretation_evidence VARCHAR(300) NULL,
 UNIQUE(dictionary_version,raw_code)
);
CREATE TABLE game_attribute_value (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, snapshot_id VARCHAR(120) NOT NULL,
 game_player_id VARCHAR(80) NOT NULL, definition_id VARCHAR(150) NOT NULL,
 raw_value VARCHAR(2000) NULL, numeric_value DECIMAL(16,4) NULL,
 quality VARCHAR(30) NOT NULL, source_path VARCHAR(500) NOT NULL,
 source_row_number INT NOT NULL, rule_version VARCHAR(40) NOT NULL,
 UNIQUE(snapshot_id,game_player_id,definition_id),
 INDEX(snapshot_id,definition_id,numeric_value),
 FOREIGN KEY(snapshot_id) REFERENCES game_snapshot(snapshot_id),
 FOREIGN KEY(game_player_id) REFERENCES game_player(game_player_id),
 FOREIGN KEY(definition_id) REFERENCES game_attribute_definition(definition_id)
);
CREATE TABLE player_identity_match (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, game_player_id VARCHAR(80) NOT NULL,
 real_player_id VARCHAR(80) NOT NULL, status VARCHAR(20) NOT NULL,
 evidence VARCHAR(1000) NULL, reviewer_id VARCHAR(80) NULL,
 mapping_version VARCHAR(100) NOT NULL, reviewed_at VARCHAR(30) NULL,
 version BIGINT NOT NULL DEFAULT 0,
 INDEX(game_player_id,status), INDEX(real_player_id,status),
 FOREIGN KEY(game_player_id) REFERENCES game_player(game_player_id)
);
