-- =====================================================================
--  스키마 9 → 10: 수업 중복 관련 이름을 코드의 이름과 맞춘다.
-- =====================================================================
--  * 겹침 자체는 duplicate, 중복 무시는 suppress_duplicate, 사용자에게 보여 주는 중복은 conflict로 쓴다.
--    overlap_ignore → suppress_duplicate_occupancy(SuppressDuplicateOccupancyEntity),
--    idx_overlap_ignore_second → idx_suppress_duplicate_occupancy_second, v_overlap → v_duplicate.
--    v_conflict는 이름을 그대로 둔다.
--  * 행과 열은 그대로다. 뷰는 지웠다가 다시 만든다. 아래 정의는 스키마 10 시점의 schema.sql과 같다.
-- =====================================================================

DROP VIEW IF EXISTS v_conflict;
DROP VIEW IF EXISTS v_overlap;
DROP INDEX IF EXISTS idx_overlap_ignore_second;

ALTER TABLE overlap_ignore RENAME TO suppress_duplicate_occupancy;

CREATE INDEX idx_suppress_duplicate_occupancy_second ON suppress_duplicate_occupancy (occupancy_id_2);

-- 같은 강의실·같은 날짜에 시간이 겹치는 발생분 쌍(경고를 무시한 쌍도 저장 검사에 포함).
--   occupancy_id_1 < occupancy_id_2로 한 쌍당 한 행만 나온다.
CREATE VIEW v_duplicate AS
SELECT a.classroom_id,
       a.occurrence_date,
       a.occupancy_id AS occupancy_id_1,
       a.usage_id     AS usage_id_1,
       a.start_time   AS start_time_1,
       a.end_time     AS end_time_1,
       b.occupancy_id AS occupancy_id_2,
       b.usage_id     AS usage_id_2,
       b.start_time   AS start_time_2,
       b.end_time     AS end_time_2
  FROM v_effective_occupancy a
  JOIN v_effective_occupancy b
    ON b.classroom_id    = a.classroom_id
   AND b.occurrence_date = a.occurrence_date
   AND b.occupancy_id    > a.occupancy_id
   AND b.start_time      < a.end_time
   AND a.start_time      < b.end_time;

CREATE VIEW v_conflict AS
SELECT o.* FROM v_duplicate o
 WHERE NOT EXISTS (SELECT 1 FROM suppress_duplicate_occupancy i
                    WHERE i.occupancy_id_1 = o.occupancy_id_1
                      AND i.occupancy_id_2 = o.occupancy_id_2);

PRAGMA user_version = 10;
