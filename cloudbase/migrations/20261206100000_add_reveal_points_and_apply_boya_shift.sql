-- Repair the deployed landmark schema without replaying the old coordinate migration.
-- The historical 20261110180000 migration was never applied to the current environment.

BEGIN;

ALTER TABLE landmarks
  ADD COLUMN IF NOT EXISTS reveal_points jsonb NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE landmarks
  DROP CONSTRAINT IF EXISTS ck_landmarks_reveal_points_array;

ALTER TABLE landmarks
  ADD CONSTRAINT ck_landmarks_reveal_points_array
  CHECK (jsonb_typeof(reveal_points) = 'array')
  NOT VALID;

ALTER TABLE landmarks
  VALIDATE CONSTRAINT ck_landmarks_reveal_points_array;

UPDATE landmarks SET
  reveal_points = '[
    {"latitude":39.735705,"longitude":116.170333},
    {"latitude":39.734873,"longitude":116.168265},
    {"latitude":39.734074,"longitude":116.170034}
  ]'::jsonb
WHERE id = 'lmk_north_lake';

UPDATE landmarks SET
  latitude = 39.726251,
  longitude = 116.169149,
  coordinate_system = 'GCJ02',
  coordinate_verified = false
WHERE id = 'lmk_south_boya';

DO $$
DECLARE
  reveal_point_count integer;
  boya_count integer;
BEGIN
  SELECT jsonb_array_length(reveal_points)
  INTO reveal_point_count
  FROM landmarks
  WHERE id = 'lmk_north_lake';

  SELECT COUNT(*)
  INTO boya_count
  FROM landmarks
  WHERE id = 'lmk_south_boya'
    AND latitude = 39.726251
    AND longitude = 116.169149
    AND coordinate_verified = false;

  IF reveal_point_count <> 3 THEN
    RAISE EXCEPTION 'Expected 3 North Lake reveal points, got %', reveal_point_count;
  END IF;
  IF boya_count <> 1 THEN
    RAISE EXCEPTION 'Expected the Boya north-shift update to affect one row, got %', boya_count;
  END IF;
END $$;

INSERT INTO cloudbase_migrations.schema_migrations (version, statements, name)
VALUES (
  '20261206100000',
  ARRAY['applied via tcb db execute from add_reveal_points_and_apply_boya_shift.sql'],
  'add_reveal_points_and_apply_boya_shift'
)
ON CONFLICT (version) DO NOTHING;

COMMIT;
