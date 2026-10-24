-- Keep the authority's rule configuration with each offer; later defaults cannot rewrite history.
ALTER TABLE sim_offer_terms ADD COLUMN engineConfigJson LONGTEXT NULL;
