-- =====================================================================
--  스키마 1 → 2 : 뷰 v_occurrence 의 이름을 v_effective_occupancy 로 바꾼다.
-- =====================================================================
--  SQLite 는 뷰 이름을 ALTER 로 바꿀 수 없으므로 지우고 다시 만든다.
--  v_conflict 는 v_occurrence 를 참조하므로 함께 다시 만든다.
--  아래 뷰 정의는 스키마 2 시점의 schema.sql 과 같다. 테이블과 데이터는 건드리지 않는다.
-- =====================================================================

DROP VIEW IF EXISTS v_conflict;
DROP VIEW IF EXISTS v_occurrence;

-- 실제 점유 발생분: 반복 규칙을 날짜별로 펼치고 예외(취소/변경)를 적용한 결과.
--   * 취소된 장소사용(is_canceled = 1)과 CANCEL 예외에 해당하는 날짜는 제외된다.
--   * 승인 대기(is_pending = 1) 건은 포함하되 플래그로 구분한다.
--   주간/전체 사용현황표는 이 뷰를 classroom_id + 날짜 범위로 조회해 만든다.
CREATE VIEW v_effective_occupancy AS
WITH RECURSIVE expanded (occupancy_id, occurrence_date, last_date) AS (
    SELECT o.id,
           date(o.start_date,
                '+' || ((o.day_of_week - ((CAST(strftime('%w', o.start_date) AS INTEGER) + 6) % 7 + 1) + 7) % 7) || ' days'),
           o.end_date
      FROM room_occupancy o
      JOIN room_usage u ON u.id = o.usage_id
     WHERE u.is_canceled = 0
    UNION ALL
    SELECT occupancy_id, date(occurrence_date, '+7 days'), last_date
      FROM expanded
     WHERE date(occurrence_date, '+7 days') <= last_date
)
SELECT e.occupancy_id,
       o.usage_id,
       e.occurrence_date,
       o.day_of_week,
       COALESCE(x.new_classroom_id, o.classroom_id) AS classroom_id,
       COALESCE(x.new_start_time,   o.start_time)   AS start_time,
       COALESCE(x.new_end_time,     o.end_time)     AS end_time,
       x.id                                         AS exception_id,
       u.usage_type,
       u.usage_name,
       u.user_name,
       u.department,
       u.headcount,
       u.is_pending
  FROM expanded e
  JOIN room_occupancy o ON o.id = e.occupancy_id
  JOIN room_usage     u ON u.id = o.usage_id
  LEFT JOIN room_occupancy_delta x
         ON x.occupancy_id = e.occupancy_id
        AND e.occurrence_date BETWEEN x.start_date AND x.end_date
 WHERE e.occurrence_date <= e.last_date
   AND (x.id IS NULL OR x.exception_type = 'MODIFY');

-- 같은 강의실·같은 날짜에 시간이 겹치는 발생분 쌍 (무시 처리된 쌍은 제외).
--   occupancy_id_1 < occupancy_id_2 로 한 쌍당 한 행만 나온다.
CREATE VIEW v_conflict AS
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
   AND a.start_time      < b.end_time
 WHERE NOT EXISTS (SELECT 1 FROM overlap_ignore i
                    WHERE i.occupancy_id_1 = a.occupancy_id
                      AND i.occupancy_id_2 = b.occupancy_id);


PRAGMA user_version = 2;
