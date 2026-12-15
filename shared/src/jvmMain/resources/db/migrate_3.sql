-- =====================================================================
--  스키마 2 → 3 : room_usage.usage_type 에 'BLOCK'(사용 블락)을 더한다.
-- =====================================================================
--  SQLite 는 CHECK 제약을 ALTER 로 바꿀 수 없으므로 room_usage 를 새로 만들어 옮긴다
--  (https://www.sqlite.org/lang_altertable.html 의 '다른 스키마 변경' 절차).
--  * 외래 키를 끈 채로 실행해야 한다. 켜 둔 채 DROP TABLE 하면 ON DELETE CASCADE 로
--    세부내역·필요한 프로그램이 지워진다. SqliteConnector.migrate 가 끄고, 끝난 뒤 foreign_key_check 로 확인한다.
--  * room_usage 를 참조하는 트리거와 뷰는 지웠다가 같은 정의로 다시 만든다.
--    아래 정의는 스키마 3 시점의 schema.sql 과 같다.
-- =====================================================================

DROP VIEW IF EXISTS v_conflict;
DROP VIEW IF EXISTS v_effective_occupancy;
DROP TRIGGER IF EXISTS trg_occupancy_within_usage_insert;
DROP TRIGGER IF EXISTS trg_occupancy_within_usage_update;
DROP TRIGGER IF EXISTS trg_usage_period_update;

CREATE TABLE room_usage_new (
    id           INTEGER PRIMARY KEY,
    usage_type   TEXT    NOT NULL CHECK (usage_type IN (
                     'REGULAR_CLASS',      -- 정규수업
                     'NON_REGULAR_CLASS',  -- 정규수업 이외
                     'EXAM_RENTAL',        -- 시험대여
                     'EXTERNAL_RENTAL',    -- 외부대여
                     'BLOCK'               -- 사용 블락 (대여불가 기간 등)
                 )),
    is_pending   INTEGER NOT NULL DEFAULT 0 CHECK (is_pending IN (0, 1)),
    semester_id  INTEGER NOT NULL REFERENCES semester (id) ON DELETE RESTRICT,
    applied_on   TEXT    NOT NULL CHECK (applied_on IS date(applied_on)),              -- 신청날짜
    headcount    INTEGER NOT NULL CHECK (headcount > 0),                               -- 사용인원
    usage_name   TEXT    NOT NULL CHECK (length(trim(usage_name)) > 0),                -- 사용이름 (과목명/행사명)
    user_name    TEXT    NOT NULL CHECK (length(trim(user_name)) > 0),                 -- 사용자명
    department   TEXT             CHECK (department   IS NULL OR length(trim(department))   > 0),  -- 사용부서
    user_contact TEXT             CHECK (user_contact IS NULL OR length(trim(user_contact)) > 0),  -- 사용자연락처
    start_date   TEXT    NOT NULL CHECK (start_date IS date(start_date)),
    end_date     TEXT    NOT NULL CHECK (end_date   IS date(end_date)),
    is_canceled  INTEGER NOT NULL DEFAULT 0 CHECK (is_canceled IN (0, 1)),
    memo         TEXT,

    CHECK (start_date <= end_date)
) STRICT;

INSERT INTO room_usage_new (id, usage_type, is_pending, semester_id, applied_on, headcount, usage_name, user_name, department, user_contact, start_date, end_date, is_canceled, memo)
SELECT id, usage_type, is_pending, semester_id, applied_on, headcount, usage_name, user_name, department, user_contact, start_date, end_date, is_canceled, memo FROM room_usage;

DROP TABLE room_usage;
ALTER TABLE room_usage_new RENAME TO room_usage;

CREATE INDEX idx_room_usage_semester ON room_usage (semester_id);

-- 세부내역 기간은 장소사용 기간 안에 있어야 한다.
CREATE TRIGGER trg_occupancy_within_usage_insert
BEFORE INSERT ON room_occupancy
FOR EACH ROW
WHEN EXISTS (SELECT 1 FROM room_usage u
              WHERE u.id = NEW.usage_id
                AND (NEW.start_date < u.start_date OR NEW.end_date > u.end_date))
BEGIN
    SELECT RAISE(ABORT, 'room_occupancy: period must be within room_usage period');
END;

CREATE TRIGGER trg_occupancy_within_usage_update
BEFORE UPDATE OF usage_id, start_date, end_date ON room_occupancy
FOR EACH ROW
WHEN EXISTS (SELECT 1 FROM room_usage u
              WHERE u.id = NEW.usage_id
                AND (NEW.start_date < u.start_date OR NEW.end_date > u.end_date))
BEGIN
    SELECT RAISE(ABORT, 'room_occupancy: period must be within room_usage period');
END;

-- 장소사용 기간을 줄일 때 세부내역이 밖으로 벗어나면 안 된다.
CREATE TRIGGER trg_usage_period_update
BEFORE UPDATE OF start_date, end_date ON room_usage
FOR EACH ROW
WHEN EXISTS (SELECT 1 FROM room_occupancy o
              WHERE o.usage_id = NEW.id
                AND (o.start_date < NEW.start_date OR o.end_date > NEW.end_date))
BEGIN
    SELECT RAISE(ABORT, 'room_usage: period must contain all of its room_occupancy periods');
END;

-- 실제 점유 발생분: 반복 규칙을 날짜별로 펼치고 예외(취소/변경)를 적용한 결과.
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


PRAGMA user_version = 3;
