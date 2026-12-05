-- 2026-12-06 博雅现场定位微调：中心向正北移动约 10 米。
-- 仅移动地标中心，保留既有 110 × 72 米打卡范围；调整后仍需真机复测。

BEGIN;

UPDATE landmarks SET
  latitude = 39.726251,
  longitude = 116.169149,
  coordinate_system = 'GCJ02',
  coordinate_verified = false
WHERE id = 'lmk_south_boya';

DO $$
DECLARE
  updated_count integer;
BEGIN
  SELECT COUNT(*)
  INTO updated_count
  FROM landmarks
  WHERE id = 'lmk_south_boya'
    AND latitude = 39.726251
    AND longitude = 116.169149
    AND coordinate_system = 'GCJ02'
    AND coordinate_verified = false;

  IF updated_count <> 1 THEN
    RAISE EXCEPTION 'Expected lmk_south_boya to move north by 10m, got % updated rows', updated_count;
  END IF;
END $$;

COMMIT;
