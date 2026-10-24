-- Additive exchange, manual-buyout and clause audit fields.
ALTER TABLE sim_offer_terms ADD COLUMN exchangeAssetsJson LONGTEXT NULL;
ALTER TABLE sim_loan ADD COLUMN buyoutType VARCHAR(20) NULL;
ALTER TABLE sim_loan ADD COLUMN buyoutAmount DECIMAL(18,2) NULL;
ALTER TABLE sim_loan ADD COLUMN borrowerSalarySharePercent DECIMAL(18,2) NULL;
ALTER TABLE sim_trade_clause ADD COLUMN triggeredByTransferId VARCHAR(80) NULL;
CREATE INDEX ix_trade_clause_trigger ON sim_trade_clause(triggeredByTransferId);
ALTER TABLE sim_finance_entry ADD COLUMN obligationId VARCHAR(80) NULL;
CREATE INDEX ix_finance_entry_obligation ON sim_finance_entry(obligationId);
CREATE UNIQUE INDEX uk_sim_obligation_clause ON sim_obligation(clauseId);

CREATE TABLE sim_offer_asset (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  scenarioId VARCHAR(80) NOT NULL,
  offerId VARCHAR(80) NOT NULL,
  transferId VARCHAR(80) NOT NULL,
  playerId VARCHAR(80) NOT NULL,
  fromClub VARCHAR(80) NOT NULL,
  toClub VARCHAR(80) NOT NULL,
  valuationSnapshot DECIMAL(18,2) NULL,
  annualSalary DECIMAL(18,2) NULL,
  contractYears INT NULL,
  squadRole VARCHAR(30) NULL,
  status VARCHAR(30) NULL,
  source VARCHAR(30) NULL,
  contractAccepted BIT NOT NULL,
  createdAt BIGINT NOT NULL,
  UNIQUE KEY uk_offer_asset_player (offerId,playerId),
  KEY ix_offer_asset_transfer (transferId)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
