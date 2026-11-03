-- Preserve each simulated club's AI personality across page reloads and service restarts.
ALTER TABLE sim_club ADD COLUMN personality VARCHAR(30) NULL;
