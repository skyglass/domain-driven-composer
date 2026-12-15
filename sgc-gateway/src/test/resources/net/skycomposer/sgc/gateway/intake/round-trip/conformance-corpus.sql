SELECT 1::int AS i, 'a'::text AS t, DATE '2026-12-09' AS d, 1.5::numeric AS n, true AS b, NULL AS z
CREATE TABLE round_trip (id int PRIMARY KEY, v text)
INSERT INTO round_trip VALUES (1, 'a'), (2, NULL)
UPDATE round_trip SET v = 'b' WHERE id = 2
SELECT id, v FROM round_trip ORDER BY id
DELETE FROM round_trip WHERE id = 1
SELECT 1/0
SELEC 1
SELECT * FROM missing_table
SET TIME ZONE 'UTC'
SHOW TIME ZONE
SET search_path TO public
SELECT current_user
CREATE ROLE round_trip_other
ALTER TABLE round_trip ADD COLUMN w int
DROP TABLE round_trip
