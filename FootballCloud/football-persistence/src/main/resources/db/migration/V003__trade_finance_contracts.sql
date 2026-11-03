-- Additive trade-simulation data only. Apply once after a project-schema backup.
-- Existing REAL and GAME facts remain read-only; unknown contracts are not backfilled as free agents.
CREATE TABLE sim_finance_account (
  clubId VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  cashBalance DECIMAL(18,2) NOT NULL,
  initialBalance DECIMAL(18,2) NOT NULL,
  reservedObligations DECIMAL(18,2) NOT NULL,
  initializedAt BIGINT NOT NULL,
  firstSettlementAt BIGINT NULL,
  version BIGINT NOT NULL,
  KEY ix_finance_scenario (scenarioId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_finance_entry (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  clubId VARCHAR(80) NOT NULL,
  offerId VARCHAR(80) NULL,
  transferId VARCHAR(80) NULL,
  actorId VARCHAR(80) NULL,
  type VARCHAR(30) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  balanceAfter DECIMAL(18,2) NOT NULL,
  reason VARCHAR(1000) NULL,
  recordedAt BIGINT NOT NULL,
  KEY ix_finance_entry_club (scenarioId,clubId,recordedAt),
  KEY ix_finance_entry_transfer (transferId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_obligation (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  clubId VARCHAR(80) NOT NULL,
  offerId VARCHAR(80) NULL,
  transferId VARCHAR(80) NULL,
  clauseId VARCHAR(80) NULL,
  type VARCHAR(30) NOT NULL,
  status VARCHAR(30) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  sequenceNumber INT NOT NULL,
  dueAt BIGINT NULL,
  settledAt BIGINT NULL,
  createdAt BIGINT NOT NULL,
  version BIGINT NOT NULL,
  KEY ix_obligation_pending (scenarioId,clubId,status),
  KEY ix_obligation_transfer (transferId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_offer_terms (
  offerId VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  upfrontAmount DECIMAL(18,2) NOT NULL,
  installmentsJson LONGTEXT NULL,
  exchangePlayerIdsJson LONGTEXT NULL,
  clausesJson LONGTEXT NULL,
  annualSalary DECIMAL(18,2) NULL,
  signingFee DECIMAL(18,2) NULL,
  agentFee DECIMAL(18,2) NULL,
  valuationAmount DECIMAL(18,2) NULL,
  aiTargetAmount DECIMAL(18,2) NULL,
  contractYears INT NULL,
  squadRole VARCHAR(30) NULL,
  valuationSource VARCHAR(30) NULL,
  aiResponse VARCHAR(30) NULL,
  valuationRuleVersion VARCHAR(40) NULL,
  clubRound INT NOT NULL,
  contractRound INT NOT NULL,
  version BIGINT NOT NULL,
  KEY ix_offer_terms_scenario (scenarioId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_player_contract (
  playerId VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  clubId VARCHAR(80) NOT NULL,
  annualSalary DECIMAL(18,2) NOT NULL,
  signingFee DECIMAL(18,2) NOT NULL,
  agentFee DECIMAL(18,2) NOT NULL,
  years INT NOT NULL,
  squadRole VARCHAR(30) NOT NULL,
  status VARCHAR(30) NOT NULL,
  source VARCHAR(30) NOT NULL,
  signedAt BIGINT NOT NULL,
  version BIGINT NOT NULL,
  KEY ix_contract_club (scenarioId,clubId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_trade_clause (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  transferId VARCHAR(80) NOT NULL,
  type VARCHAR(30) NOT NULL,
  status VARCHAR(30) NOT NULL,
  beneficiaryClub VARCHAR(80) NULL,
  debtorClub VARCHAR(80) NULL,
  triggerEventId VARCHAR(80) NULL,
  amount DECIMAL(18,2) NULL,
  percentage DECIMAL(18,2) NULL,
  threshold DECIMAL(18,2) NULL,
  conditionType VARCHAR(80) NULL,
  termsJson LONGTEXT NULL,
  version BIGINT NOT NULL,
  KEY ix_clause_transfer (transferId),
  KEY ix_clause_pending (scenarioId,debtorClub,status)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sim_trade_context (
  id VARCHAR(64) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  clubId VARCHAR(80) NOT NULL,
  ownerId VARCHAR(80) NOT NULL,
  lineupId VARCHAR(80) NOT NULL,
  selectedAt BIGINT NOT NULL,
  version BIGINT NOT NULL,
  UNIQUE KEY uk_trade_context_owner (scenarioId,clubId,ownerId),
  KEY ix_trade_context_lineup (lineupId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
