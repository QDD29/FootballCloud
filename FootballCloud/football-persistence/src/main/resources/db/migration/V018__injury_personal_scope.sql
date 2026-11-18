-- A "my team" rehearsal lineup is a personal REAL-context plan with no simulation scenario or club.
-- Injury state therefore has to survive without those two references; they stay nullable and keep their FKs.
ALTER TABLE sim_injury
 MODIFY scenarioId VARCHAR(80) NULL,
 MODIFY clubId VARCHAR(80) NULL;
