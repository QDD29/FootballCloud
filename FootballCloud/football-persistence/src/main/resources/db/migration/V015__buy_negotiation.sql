CREATE TABLE usr_buy_negotiation (
 id VARCHAR(80) NOT NULL PRIMARY KEY,
 ownerId VARCHAR(80) NOT NULL, lineupId VARCHAR(80) NOT NULL,
 scenarioId VARCHAR(80) NOT NULL, clubId VARCHAR(80) NOT NULL,
 playerId VARCHAR(80) NOT NULL, offerId VARCHAR(80) NOT NULL,
 sourceRunId VARCHAR(80), leaseId VARCHAR(80), approvalId VARCHAR(80),
 status VARCHAR(32) NOT NULL, stage VARCHAR(32) NOT NULL, control VARCHAR(32) NOT NULL,
 requestHash VARCHAR(64) NOT NULL, approvalHash VARCHAR(64), settingsFingerprint VARCHAR(64),
 limitsJson LONGTEXT, policyJson LONGTEXT, dialogueJson LONGTEXT,
 counterJson LONGTEXT, proposalJson LONGTEXT, requestsJson LONGTEXT,
 errorMessage VARCHAR(500), leaseUntil BIGINT NOT NULL, createdAt BIGINT NOT NULL,
 updatedAt BIGINT NOT NULL, approvalUntil BIGINT NOT NULL,
 clubRounds INT NOT NULL, playerRounds INT NOT NULL, version BIGINT NOT NULL,
 UNIQUE KEY uq_buy_negotiation_offer (offerId),
 KEY ix_buy_negotiation_owner_save (ownerId,lineupId),
 KEY ix_buy_negotiation_source (sourceRunId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
