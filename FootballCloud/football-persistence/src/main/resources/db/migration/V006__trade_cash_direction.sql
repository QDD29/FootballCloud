-- Exchange deals can have either club paying the cash difference.
ALTER TABLE sim_offer_terms ADD COLUMN cashPayerClub VARCHAR(80) NULL;
