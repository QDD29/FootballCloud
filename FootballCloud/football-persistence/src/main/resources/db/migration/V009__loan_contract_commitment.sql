-- Preserve a pre-loan simulated contract and report only the borrower's agreed salary share.
ALTER TABLE sim_loan ADD COLUMN parentContractJson LONGTEXT NULL;
ALTER TABLE sim_player_contract ADD COLUMN salaryCommitment DECIMAL(18,2) NULL;
