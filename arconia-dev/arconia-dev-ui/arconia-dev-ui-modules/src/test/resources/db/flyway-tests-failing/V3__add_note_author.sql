-- Fails on purpose: the table doesn't exist.
ALTER TABLE missing_table ADD COLUMN author VARCHAR(100);
