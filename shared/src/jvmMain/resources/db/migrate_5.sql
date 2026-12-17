-- 이전에 저장한 복합 변경은 보존하고 신규 변경부터 시간과 장소 중 하나만 허용한다.
ALTER TABLE room_occupancy_delta ADD COLUMN reason TEXT CHECK (reason IS NULL OR length(trim(reason)) > 0);
-- 기존 방학이 계절학기를 포함하던 자료만 보정한다.
UPDATE semester SET vacation_start_date = date(seasonal_end_date, '+1 day')
 WHERE vacation_start_date <= seasonal_start_date AND seasonal_end_date < vacation_end_date;
DROP VIEW v_conflict;
CREATE TRIGGER trg_delta_change_kind_insert
BEFORE INSERT ON room_occupancy_delta
WHEN NEW.new_classroom_id IS NOT NULL AND (NEW.new_start_time IS NOT NULL OR NEW.new_end_time IS NOT NULL)
BEGIN
    SELECT RAISE(ABORT, 'change room or time, not both');
END;
CREATE VIEW v_overlap AS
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
SELECT o.* FROM v_overlap o
 WHERE NOT EXISTS (SELECT 1 FROM overlap_ignore i
                    WHERE i.occupancy_id_1 = o.occupancy_id_1
                      AND i.occupancy_id_2 = o.occupancy_id_2);

PRAGMA user_version = 5;
