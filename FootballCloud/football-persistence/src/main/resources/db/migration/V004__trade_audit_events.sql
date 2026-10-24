-- Additive proposal and audit history for simulated trades.
ALTER TABLE sim_finance_account ADD COLUMN budgetOrigin VARCHAR(30) NULL;
ALTER TABLE sim_finance_entry ADD COLUMN balanceBefore DECIMAL(18,2) NULL;
ALTER TABLE sim_finance_entry ADD COLUMN idempotencyKey VARCHAR(80) NULL;
CREATE INDEX ix_finance_entry_request ON sim_finance_entry(scenarioId,clubId,idempotencyKey);

ALTER TABLE sim_event ADD COLUMN dataOrigin VARCHAR(20) NULL;
ALTER TABLE sim_event ADD COLUMN eventPayload LONGTEXT NULL;
ALTER TABLE sim_event ADD COLUMN randomSeed BIGINT NULL;

ALTER TABLE sim_trade_clause ADD COLUMN createdAt BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sim_trade_clause ADD COLUMN settledAt BIGINT NULL;

CREATE TABLE sim_offer_revision (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  offerId VARCHAR(80) NOT NULL,
  stage VARCHAR(30) NOT NULL,
  createdBy VARCHAR(30) NOT NULL,
  responseType VARCHAR(30) NOT NULL,
  roundNumber INT NOT NULL,
  payloadJson LONGTEXT NULL,
  effectiveValue DECIMAL(18,2) NULL,
  targetValue DECIMAL(18,2) NULL,
  ruleVersion VARCHAR(40) NULL,
  randomSeed BIGINT NOT NULL,
  createdAt BIGINT NOT NULL,
  UNIQUE KEY uk_offer_revision_round (offerId,stage,roundNumber),
  KEY ix_offer_revision_scenario (scenarioId,createdAt)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
