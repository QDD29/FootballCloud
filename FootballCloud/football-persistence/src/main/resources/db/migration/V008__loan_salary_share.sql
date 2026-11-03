-- Manual loan salary-sharing promise; wages are never deducted automatically.
ALTER TABLE sim_offer_terms ADD COLUMN borrowerSalarySharePercent DECIMAL(5,2) NULL;
