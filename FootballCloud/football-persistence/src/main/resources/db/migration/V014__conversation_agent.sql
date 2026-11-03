-- User-owned model settings and resumable conversations. Credentials are encrypted outside SQL.
CREATE TABLE usr_agent_settings (
 ownerId VARCHAR(80) NOT NULL PRIMARY KEY, provider VARCHAR(32) NOT NULL,
 modelName VARCHAR(160) NOT NULL, baseUrl VARCHAR(500) NOT NULL,
 encryptedKey LONGTEXT, webEnabled BIT NOT NULL DEFAULT 1, maxSteps INT NOT NULL DEFAULT 24,
 updatedAt BIGINT NOT NULL, version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE usr_agent_run (
 id VARCHAR(80) NOT NULL PRIMARY KEY, ownerId VARCHAR(80) NOT NULL, lineupId VARCHAR(80) NOT NULL,
 scenarioId VARCHAR(80) NOT NULL, clubId VARCHAR(80) NOT NULL, title VARCHAR(160) NOT NULL,
 status VARCHAR(32) NOT NULL, requirementsJson LONGTEXT, leaseId VARCHAR(80),
 pendingApprovalId VARCHAR(80), settingsFingerprint VARCHAR(64), leaseUntil BIGINT NOT NULL DEFAULT 0,
 createdAt BIGINT NOT NULL, updatedAt BIGINT NOT NULL, lastUserSequence BIGINT NOT NULL DEFAULT 0,
 requirementsSequence BIGINT NOT NULL DEFAULT 0, inputTokens BIGINT NOT NULL DEFAULT 0,
 outputTokens BIGINT NOT NULL DEFAULT 0, nextSequence INT NOT NULL DEFAULT 1,
 stepsThisTurn INT NOT NULL DEFAULT 0, version BIGINT NOT NULL DEFAULT 0,
 KEY ix_agent_run_owner (ownerId,lineupId,updatedAt)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE usr_agent_message (
 id VARCHAR(80) NOT NULL PRIMARY KEY, runId VARCHAR(80) NOT NULL, role VARCHAR(16) NOT NULL,
 clientMessageId VARCHAR(80), text LONGTEXT, wireJson LONGTEXT,
 sequenceNumber INT NOT NULL, createdAt BIGINT NOT NULL,
 UNIQUE KEY ux_agent_message_sequence (runId,sequenceNumber),
 UNIQUE KEY ux_agent_message_client (runId,clientMessageId),
 CONSTRAINT fk_agent_message_run FOREIGN KEY (runId) REFERENCES usr_agent_run(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE usr_agent_step (
 id VARCHAR(80) NOT NULL PRIMARY KEY, runId VARCHAR(80) NOT NULL, toolName VARCHAR(64) NOT NULL,
 status VARCHAR(24) NOT NULL, argumentsJson LONGTEXT, resultJson LONGTEXT,
 sequenceNumber INT NOT NULL, createdAt BIGINT NOT NULL,
 KEY ix_agent_step_run (runId,sequenceNumber),
 CONSTRAINT fk_agent_step_run FOREIGN KEY (runId) REFERENCES usr_agent_run(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE usr_agent_approval (
 id VARCHAR(80) NOT NULL PRIMARY KEY, runId VARCHAR(80) NOT NULL, ownerId VARCHAR(80) NOT NULL,
 action VARCHAR(32) NOT NULL, status VARCHAR(32) NOT NULL, targetId VARCHAR(80) NOT NULL,
 snapshotHash VARCHAR(64) NOT NULL, snapshotJson LONGTEXT, payloadJson LONGTEXT, resultJson LONGTEXT,
 createdAt BIGINT NOT NULL, expiresAt BIGINT NOT NULL, consumedAt BIGINT NOT NULL DEFAULT 0,
 version BIGINT NOT NULL DEFAULT 0,
 KEY ix_agent_approval_run (runId),
 CONSTRAINT fk_agent_approval_run FOREIGN KEY (runId) REFERENCES usr_agent_run(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE usr_agent_evidence (
 id VARCHAR(80) NOT NULL PRIMARY KEY, runId VARCHAR(80) NOT NULL, sourceType VARCHAR(32) NOT NULL,
 url VARCHAR(1000), title VARCHAR(500), publishedAt VARCHAR(80), content LONGTEXT,
 retrievedAt BIGINT NOT NULL,
 KEY ix_agent_evidence_run (runId),
 CONSTRAINT fk_agent_evidence_run FOREIGN KEY (runId) REFERENCES usr_agent_run(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
