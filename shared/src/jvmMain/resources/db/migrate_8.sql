-- =====================================================================
--  스키마 7 → 8: 번호(id)를 AUTOINCREMENT로 바꿔, 지운 행의 번호가 다시 쓰이지 않게 한다.
-- =====================================================================
--  * 스키마 7까지는 가장 큰 번호의 행을 지우면 다음에 넣는 행이 그 번호를 이어받았다.
--    같은 파일을 두 곳에서 열어 두면, 한쪽의 낡은 화면에서 옛 번호로 보낸 삭제·수정이 그 번호를 이어받은
--    다른 신청·일정에 닿을 수 있었다.
--  * 대상: semester, classroom, program, room_usage, room_occupancy, room_occupancy_delta.
--    행의 번호와 내용은 그대로 옮긴다. 다음 번호는 옮긴 행의 가장 큰 번호 다음부터다.
--  * 테이블을 새로 만들어 옮기므로 외래 키를 끈 채로 실행해야 한다(SqliteSession.migrate 참고).
--    트리거와 뷰는 지웠다가 다시 만든다. 아래 정의는 스키마 8 시점의 schema.sql과 같다.
-- =====================================================================

DROP VIEW IF EXISTS v_conflict;
DROP VIEW IF EXISTS v_overlap;
DROP VIEW IF EXISTS v_effective_occupancy;
DROP TRIGGER IF EXISTS trg_occupancy_within_usage_insert;
DROP TRIGGER IF EXISTS trg_occupancy_within_usage_update;
DROP TRIGGER IF EXISTS trg_usage_period_update;
DROP TRIGGER IF EXISTS trg_occupancy_period_update;
DROP TRIGGER IF EXISTS trg_occupancy_time_update;
DROP TRIGGER IF EXISTS trg_delta_validate_insert;
DROP TRIGGER IF EXISTS trg_delta_validate_update;
DROP TRIGGER IF EXISTS trg_delta_change_kind_insert;

CREATE TABLE semester_new (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    name                TEXT    NOT NULL UNIQUE CHECK (length(trim(name)) > 0),   -- 예: '2026-1'
    regular_start_date  TEXT    NOT NULL CHECK (regular_start_date  IS date(regular_start_date)),
    regular_end_date    TEXT    NOT NULL CHECK (regular_end_date    IS date(regular_end_date)),
    seasonal_start_date TEXT    NOT NULL CHECK (seasonal_start_date IS date(seasonal_start_date)),
    seasonal_end_date   TEXT    NOT NULL CHECK (seasonal_end_date   IS date(seasonal_end_date)),
    vacation_start_date TEXT    NOT NULL CHECK (vacation_start_date IS date(vacation_start_date)),
    vacation_end_date   TEXT    NOT NULL CHECK (vacation_end_date   IS date(vacation_end_date)),

    CHECK (regular_start_date  <= regular_end_date),
    CHECK (seasonal_start_date <= seasonal_end_date),
    CHECK (vacation_start_date <= vacation_end_date)
) STRICT;

INSERT INTO semester_new (id, name, regular_start_date, regular_end_date, seasonal_start_date, seasonal_end_date, vacation_start_date, vacation_end_date)
SELECT id, name, regular_start_date, regular_end_date, seasonal_start_date, seasonal_end_date, vacation_start_date, vacation_end_date FROM semester;

DROP TABLE semester;
ALTER TABLE semester_new RENAME TO semester;


CREATE TABLE classroom_new (
    id       INTEGER PRIMARY KEY AUTOINCREMENT,
    campus   TEXT    NOT NULL CHECK (campus IN ('CAMPUS_1', 'CAMPUS_2')),   -- 1캠/2캠
    name     TEXT    NOT NULL CHECK (length(trim(name)) > 0),
    capacity INTEGER NOT NULL CHECK (capacity >= 0),                       -- 수용정원

    UNIQUE (campus, name)
) STRICT;

INSERT INTO classroom_new (id, campus, name, capacity)
SELECT id, campus, name, capacity FROM classroom;

DROP TABLE classroom;
ALTER TABLE classroom_new RENAME TO classroom;


CREATE TABLE program_new (
    id   INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT    NOT NULL UNIQUE COLLATE NOCASE CHECK (length(trim(name)) > 0)
) STRICT;

INSERT INTO program_new (id, name)
SELECT id, name FROM program;

DROP TABLE program;
ALTER TABLE program_new RENAME TO program;


CREATE TABLE room_usage_new (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    usage_type   TEXT    NOT NULL CHECK (usage_type IN (
                     'REGULAR_CLASS',      -- 정규수업
                     'NON_REGULAR_CLASS',  -- 정규수업 이외
                     'EXAM_RENTAL',        -- 시험대여
                     'EXTERNAL_RENTAL',    -- 외부대여
                     'BLOCK'               -- 사용 블록(대여불가 기간 등)
                 )),
    is_pending   INTEGER NOT NULL DEFAULT 0 CHECK (is_pending IN (0, 1)),
    semester_id  INTEGER NOT NULL REFERENCES semester (id) ON DELETE RESTRICT,
    applied_on   TEXT    NOT NULL CHECK (applied_on IS date(applied_on)),              -- 신청날짜
    headcount    INTEGER NOT NULL CHECK (headcount > 0),                               -- 사용인원
    usage_name   TEXT    NOT NULL CHECK (length(trim(usage_name)) > 0),                -- 사용이름(과목명/행사명)
    user_name    TEXT    NOT NULL CHECK (length(trim(user_name)) > 0),                 -- 사용자명
    department   TEXT             CHECK (department   IS NULL OR length(trim(department))   > 0),  -- 사용부서
    user_contact TEXT             CHECK (user_contact IS NULL OR length(trim(user_contact)) > 0),  -- 사용자연락처
    start_date   TEXT    NOT NULL CHECK (start_date IS date(start_date)),
    end_date     TEXT    NOT NULL CHECK (end_date   IS date(end_date)),
    is_canceled  INTEGER NOT NULL DEFAULT 0 CHECK (is_canceled IN (0, 1)),
    memo         TEXT,
    applicant_name TEXT       CHECK (applicant_name IS NULL OR length(trim(applicant_name)) > 0),  -- 신청서 작성자(사용자와 따로 적을 때)

    CHECK (start_date <= end_date)
) STRICT;

INSERT INTO room_usage_new (id, usage_type, is_pending, semester_id, applied_on, headcount, usage_name, user_name, department, user_contact, start_date, end_date, is_canceled, memo, applicant_name)
SELECT id, usage_type, is_pending, semester_id, applied_on, headcount, usage_name, user_name, department, user_contact, start_date, end_date, is_canceled, memo, applicant_name FROM room_usage;

DROP TABLE room_usage;
ALTER TABLE room_usage_new RENAME TO room_usage;
CREATE INDEX idx_room_usage_semester ON room_usage (semester_id);


CREATE TABLE room_occupancy_new (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    usage_id     INTEGER NOT NULL REFERENCES room_usage (id) ON DELETE CASCADE,
    days         TEXT    NOT NULL CHECK (days GLOB '[01][01][01][01][01][01][01]' AND days <> '0000000'),
    start_date   TEXT    NOT NULL CHECK (start_date IS date(start_date)),
    end_date     TEXT    NOT NULL CHECK (end_date   IS date(end_date)),
    classroom_id INTEGER NOT NULL REFERENCES classroom (id) ON DELETE RESTRICT,
    start_time   TEXT    NOT NULL CHECK (start_time IS strftime('%H:%M', start_time) AND start_time < '24:00'),
    end_time     TEXT    NOT NULL CHECK (end_time   IS strftime('%H:%M', end_time)   AND end_time   < '24:00'),

    CHECK (start_date <= end_date),
    CHECK (start_time <  end_time),
    -- 기간 안에 고른 요일이 최소 한 번은 있어야 한다.
    -- (days를 두 번 이어 붙여 start_date의 요일 자리부터 기간 일수만큼 잘라 낸 곳에 '1'이 있는지 본다)
    CHECK (
        instr(substr(days || days,
                     (CAST(strftime('%w', start_date) AS INTEGER) + 6) % 7 + 1,
                     CAST(julianday(end_date) - julianday(start_date) AS INTEGER) + 1),
              '1') > 0
    )
) STRICT;

INSERT INTO room_occupancy_new (id, usage_id, days, start_date, end_date, classroom_id, start_time, end_time)
SELECT id, usage_id, days, start_date, end_date, classroom_id, start_time, end_time FROM room_occupancy;

DROP TABLE room_occupancy;
ALTER TABLE room_occupancy_new RENAME TO room_occupancy;
CREATE INDEX idx_room_occupancy_usage     ON room_occupancy (usage_id);
CREATE INDEX idx_room_occupancy_classroom ON room_occupancy (classroom_id, start_date, end_date);


CREATE TABLE room_occupancy_delta_new (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    occupancy_id     INTEGER NOT NULL REFERENCES room_occupancy (id) ON DELETE CASCADE,  -- target_ID
    exception_type   TEXT    NOT NULL CHECK (exception_type IN ('CANCEL', 'MODIFY')),
    start_date       TEXT    NOT NULL CHECK (start_date IS date(start_date)),
    end_date         TEXT    NOT NULL CHECK (end_date   IS date(end_date)),
    new_start_time   TEXT             CHECK (new_start_time IS strftime('%H:%M', new_start_time) AND (new_start_time IS NULL OR new_start_time < '24:00')),
    new_end_time     TEXT             CHECK (new_end_time   IS strftime('%H:%M', new_end_time)   AND (new_end_time   IS NULL OR new_end_time   < '24:00')),
    new_classroom_id INTEGER          REFERENCES classroom (id) ON DELETE RESTRICT,
    reason           TEXT             CHECK (reason IS NULL OR length(trim(reason)) > 0),

    CHECK (start_date <= end_date),
    -- CANCEL은 변경값을 가질 수 없고, MODIFY는 최소 하나의 변경값을 가져야 한다.
    CHECK (
        (exception_type = 'CANCEL' AND new_start_time IS NULL AND new_end_time IS NULL AND new_classroom_id IS NULL)
     OR (exception_type = 'MODIFY' AND (new_start_time IS NOT NULL OR new_end_time IS NOT NULL OR new_classroom_id IS NOT NULL))
    ),
    CHECK (new_start_time IS NULL OR new_end_time IS NULL OR new_start_time < new_end_time)
) STRICT;

INSERT INTO room_occupancy_delta_new (id, occupancy_id, exception_type, start_date, end_date, new_start_time, new_end_time, new_classroom_id, reason)
SELECT id, occupancy_id, exception_type, start_date, end_date, new_start_time, new_end_time, new_classroom_id, reason FROM room_occupancy_delta;

DROP TABLE room_occupancy_delta;
ALTER TABLE room_occupancy_delta_new RENAME TO room_occupancy_delta;
CREATE INDEX idx_room_occupancy_delta_target    ON room_occupancy_delta (occupancy_id, start_date);
CREATE INDEX idx_room_occupancy_delta_classroom ON room_occupancy_delta (new_classroom_id);


-- =====================================================================
--  무결성 트리거(CHECK로 표현할 수 없는 테이블 간 규칙)
-- =====================================================================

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

-- 세부내역 기간을 줄일 때 예외가 밖으로 벗어나면 안 된다.
CREATE TRIGGER trg_occupancy_period_update
BEFORE UPDATE OF start_date, end_date ON room_occupancy
FOR EACH ROW
WHEN EXISTS (SELECT 1 FROM room_occupancy_delta x
              WHERE x.occupancy_id = NEW.id
                AND (x.start_date < NEW.start_date OR x.end_date > NEW.end_date))
BEGIN
    SELECT RAISE(ABORT, 'room_occupancy: period must contain all of its room_occupancy_delta periods');
END;

-- 세부내역 시각을 바꿀 때, 시각 중 하나만 바꾼 MODIFY 예외의 실제 시각이 뒤집히면 안 된다.
CREATE TRIGGER trg_occupancy_time_update
BEFORE UPDATE OF start_time, end_time ON room_occupancy
FOR EACH ROW
WHEN EXISTS (SELECT 1 FROM room_occupancy_delta x
              WHERE x.occupancy_id = NEW.id
                AND x.exception_type = 'MODIFY'
                AND COALESCE(x.new_start_time, NEW.start_time) >= COALESCE(x.new_end_time, NEW.end_time))
BEGIN
    SELECT RAISE(ABORT, 'room_occupancy: time change makes a room_occupancy_delta start >= end');
END;

-- 예외 기간/시각 검증(INSERT)
CREATE TRIGGER trg_delta_validate_insert
BEFORE INSERT ON room_occupancy_delta
FOR EACH ROW
BEGIN
    SELECT RAISE(ABORT, 'room_occupancy_delta: period must be within room_occupancy period')
     WHERE EXISTS (SELECT 1 FROM room_occupancy o
                    WHERE o.id = NEW.occupancy_id
                      AND (NEW.start_date < o.start_date OR NEW.end_date > o.end_date));

    SELECT RAISE(ABORT, 'room_occupancy_delta: overlaps another exception of the same room_occupancy')
     WHERE EXISTS (SELECT 1 FROM room_occupancy_delta x
                    WHERE x.occupancy_id = NEW.occupancy_id
                      AND x.start_date <= NEW.end_date
                      AND NEW.start_date <= x.end_date);

    SELECT RAISE(ABORT, 'room_occupancy_delta: effective start_time must be before end_time')
     WHERE EXISTS (SELECT 1 FROM room_occupancy o
                    WHERE o.id = NEW.occupancy_id
                      AND NEW.exception_type = 'MODIFY'
                      AND COALESCE(NEW.new_start_time, o.start_time) >= COALESCE(NEW.new_end_time, o.end_time));
END;

-- 예외 기간/시각 검증(UPDATE)
CREATE TRIGGER trg_delta_validate_update
BEFORE UPDATE ON room_occupancy_delta
FOR EACH ROW
BEGIN
    SELECT RAISE(ABORT, 'room_occupancy_delta: period must be within room_occupancy period')
     WHERE EXISTS (SELECT 1 FROM room_occupancy o
                    WHERE o.id = NEW.occupancy_id
                      AND (NEW.start_date < o.start_date OR NEW.end_date > o.end_date));

    SELECT RAISE(ABORT, 'room_occupancy_delta: overlaps another exception of the same room_occupancy')
     WHERE EXISTS (SELECT 1 FROM room_occupancy_delta x
                    WHERE x.occupancy_id = NEW.occupancy_id
                      AND x.id <> OLD.id
                      AND x.start_date <= NEW.end_date
                      AND NEW.start_date <= x.end_date);

    SELECT RAISE(ABORT, 'room_occupancy_delta: effective start_time must be before end_time')
     WHERE EXISTS (SELECT 1 FROM room_occupancy o
                    WHERE o.id = NEW.occupancy_id
                      AND NEW.exception_type = 'MODIFY'
                      AND COALESCE(NEW.new_start_time, o.start_time) >= COALESCE(NEW.new_end_time, o.end_time));
END;


-- =====================================================================
--  조회용 뷰
-- =====================================================================

-- 실제 점유 발생분: 반복 규칙을 날짜별로 펼치고 예외(취소/변경)를 적용한 결과.
--   * 취소된 장소사용(is_canceled = 1)과 CANCEL 예외에 해당하는 날짜는 제외된다.
--   * 승인 대기(is_pending = 1) 건은 포함하되 플래그로 구분한다.
--   주간/전체 사용현황표는 이 뷰를 classroom_id + 날짜 범위로 조회해 만든다.
--   day_of_week는 그 날짜의 요일이다(1=월 … 7=일).
CREATE VIEW v_effective_occupancy AS
WITH RECURSIVE
week_day (n) AS (VALUES (1), (2), (3), (4), (5), (6), (7)),
expanded (occupancy_id, occurrence_date, last_date) AS (
    -- 고른 요일마다 start_date 당일 또는 그 뒤의 첫 날짜에서 시작해 7일씩 늘린다.
    SELECT o.id,
           date(o.start_date,
                '+' || ((w.n - ((CAST(strftime('%w', o.start_date) AS INTEGER) + 6) % 7 + 1) + 7) % 7) || ' days'),
           o.end_date
      FROM room_occupancy o
      JOIN room_usage u ON u.id = o.usage_id
      JOIN week_day   w ON substr(o.days, w.n, 1) = '1'
     WHERE u.is_canceled = 0
    UNION ALL
    SELECT occupancy_id, date(occurrence_date, '+7 days'), last_date
      FROM expanded
     WHERE date(occurrence_date, '+7 days') <= last_date
)
SELECT e.occupancy_id,
       o.usage_id,
       e.occurrence_date,
       (CAST(strftime('%w', e.occurrence_date) AS INTEGER) + 6) % 7 + 1 AS day_of_week,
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

CREATE TRIGGER trg_delta_change_kind_insert
BEFORE INSERT ON room_occupancy_delta
WHEN NEW.new_classroom_id IS NOT NULL AND (NEW.new_start_time IS NOT NULL OR NEW.new_end_time IS NOT NULL)
BEGIN
    SELECT RAISE(ABORT, 'change room or time, not both');
END;

-- 같은 강의실·같은 날짜에 시간이 겹치는 발생분 쌍(경고를 무시한 쌍도 저장 검사에 포함).
--   occupancy_id_1 < occupancy_id_2로 한 쌍당 한 행만 나온다.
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

PRAGMA user_version = 8;
