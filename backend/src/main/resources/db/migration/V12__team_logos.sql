-- The team or player a sports market is about. Markets about a whole game have both teams.
ALTER TABLE markets ADD COLUMN logo_url VARCHAR(1000);
ALTER TABLE markets ADD COLUMN other_logo_url VARCHAR(1000);
