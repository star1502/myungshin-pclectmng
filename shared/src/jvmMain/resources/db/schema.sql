-- =====================================================================
--  pclectmng: 강의실 사용 관리 DB 스키마(SQLite 3.37+ / STRICT 테이블)
-- =====================================================================
--  표기 규칙
--   * 날짜: TEXT 'YYYY-MM-DD'(CHECK (x IS date(x))로 존재하지 않는 날짜 거부)
--   * 시각: TEXT 'HH:MM'(00:00~23:59, 문자열 비교 = 시간 비교)
--   * 요일: INTEGER 1~7(ISO-8601: 1=월 … 7=일)
--   * 요일 묶음: TEXT 7글자 '0'/'1'(월요일부터 일요일 순서, 쓰는 요일이 '1'. 예: '0101000' = 화·목)
--   * 불리언: INTEGER 0/1
--   * 열거형: TEXT(Kotlin enum의 name과 동일)
--   * 번호(id): INTEGER PRIMARY KEY AUTOINCREMENT. 지운 행의 번호는 다시 쓰이지 않는다.
--     (같은 파일을 연 다른 곳의 낡은 화면에서 옛 번호로 보낸 요청이, 그 번호를 이어받은 다른 행에 닿지 않게 한다)
--
--  연결마다 반드시 `PRAGMA foreign_keys = ON;`을 실행해야 FK가 강제된다.
--  이 스크립트에는 트랜잭션 밖/안 어디서든 실행 가능하도록 BEGIN/COMMIT을 넣지 않는다.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 학기: 모든 기간(정규학기·계절학기·방학)이 반드시 있다.
-- ---------------------------------------------------------------------
CREATE TABLE semester (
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


-- ---------------------------------------------------------------------
-- 공휴일: 관공서 공휴일(대체공휴일·선거일·임시공휴일 포함). 날짜 하나에 한 행이다.
--   토·일요일과 겹치는 공휴일도 적는다. 공휴일이 아닌 토·일요일은 적지 않는다.
--   새 파일에는 한 행도 없다. 설정의 ‘공휴일’ 화면에서 해마다 넣는다.
-- ---------------------------------------------------------------------
CREATE TABLE holiday (
    holiday_date TEXT NOT NULL PRIMARY KEY CHECK (holiday_date IS date(holiday_date)),
    name         TEXT NOT NULL CHECK (length(trim(name)) > 0)   -- 예: '어린이날', '대체공휴일(광복절)'
) STRICT;


-- ---------------------------------------------------------------------
-- 강의실
--   설치된 프로그램(1:N)은 classroom_program 매핑 테이블로 표현한다.
-- ---------------------------------------------------------------------
CREATE TABLE classroom (
    id       INTEGER PRIMARY KEY AUTOINCREMENT,
    campus   TEXT    NOT NULL CHECK (campus IN ('CAMPUS_1', 'CAMPUS_2')),   -- 1캠/2캠
    name     TEXT    NOT NULL CHECK (length(trim(name)) > 0),
    capacity INTEGER NOT NULL CHECK (capacity >= 0),                       -- 수용정원
    note         TEXT             CHECK (note IS NULL OR length(trim(note)) > 0),   -- 운영 메모(배정할 때 알릴 주의 사항)
    broken_seats INTEGER NOT NULL DEFAULT 0 CHECK (broken_seats >= 0),             -- 고장 PC 수(정원에서 빼고 인원과 비교한다)

    UNIQUE (campus, name)
) STRICT;


-- ---------------------------------------------------------------------
-- 프로그램
-- ---------------------------------------------------------------------
CREATE TABLE program (
    id   INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT    NOT NULL UNIQUE COLLATE NOCASE CHECK (length(trim(name)) > 0)
) STRICT;


-- ---------------------------------------------------------------------
-- 강의실-프로그램 매핑(강의실에 설치된 프로그램)
-- ---------------------------------------------------------------------
CREATE TABLE classroom_program (
    classroom_id   INTEGER NOT NULL REFERENCES classroom (id) ON DELETE CASCADE,
    program_id     INTEGER NOT NULL REFERENCES program   (id) ON DELETE CASCADE,
    install_type   TEXT    NOT NULL CHECK (install_type IN ('DEFAULT', 'USER_INSTALLED')),  -- 기본 제공 / 사용자 설치
    installed_on   TEXT             CHECK (installed_on IS date(installed_on)),             -- 설치일
    installer_name TEXT             CHECK (installer_name IS NULL OR length(trim(installer_name)) > 0),

    PRIMARY KEY (classroom_id, program_id),
    -- 사용자 설치 프로그램은 설치일·설치자를 반드시 기록한다.
    CHECK (install_type <> 'USER_INSTALLED' OR (installed_on IS NOT NULL AND installer_name IS NOT NULL))
) STRICT;

CREATE INDEX idx_classroom_program_program ON classroom_program (program_id);


-- ---------------------------------------------------------------------
-- 장소사용(신청 1건)
--   세부 장소 점유(1:N)는 room_occupancy.usage_id로 표현한다.
-- ---------------------------------------------------------------------
CREATE TABLE room_usage (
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
    headcount    INTEGER          CHECK (headcount IS NULL OR headcount > 0),          -- 사용인원(적지 않았으면 NULL)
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

CREATE INDEX idx_room_usage_semester ON room_usage (semester_id);


-- ---------------------------------------------------------------------
-- 장소사용-프로그램 매핑(해당 사용에 필요한 프로그램)
-- ---------------------------------------------------------------------
CREATE TABLE room_usage_program (
    usage_id   INTEGER NOT NULL REFERENCES room_usage (id) ON DELETE CASCADE,
    program_id INTEGER NOT NULL REFERENCES program    (id) ON DELETE CASCADE,

    PRIMARY KEY (usage_id, program_id)
) STRICT;

CREATE INDEX idx_room_usage_program_program ON room_usage_program (program_id);


-- ---------------------------------------------------------------------
-- 장소점유 세부내역(하나의 주 단위 반복 규칙)
--   start_date~end_date 사이의 days 요일마다
--   classroom_id 강의실을 start_time~end_time 동안 점유한다.
--   days는 월요일부터 일요일까지 7글자로, 쓰는 요일은 '1'이다(예: '0101000' = 매주 화·목).
--   시간·강의실이 같은 요일은 한 행에 모은다.
--   단발성 사용(시험대여 등)은 start_date = end_date로 표현한다.
-- ---------------------------------------------------------------------
CREATE TABLE room_occupancy (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    usage_id     INTEGER NOT NULL REFERENCES room_usage (id) ON DELETE CASCADE,
    days         TEXT    NOT NULL CHECK (days GLOB '[01][01][01][01][01][01][01]' AND days <> '0000000'),
    start_date   TEXT    NOT NULL CHECK (start_date IS date(start_date)),
    end_date     TEXT    NOT NULL CHECK (end_date   IS date(end_date)),
    classroom_id INTEGER NOT NULL REFERENCES classroom (id) ON DELETE RESTRICT,
    start_time   TEXT    NOT NULL CHECK (start_time IS strftime('%H:%M', start_time) AND start_time < '24:00'),
    end_time     TEXT    NOT NULL CHECK (end_time   IS strftime('%H:%M', end_time)   AND end_time   < '24:00'),
    headcount    INTEGER          CHECK (headcount IS NULL OR headcount > 0),   -- 이 강의실에 배정한 인원(NULL이면 신청의 사용인원)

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

CREATE INDEX idx_room_occupancy_usage     ON room_occupancy (usage_id);
CREATE INDEX idx_room_occupancy_classroom ON room_occupancy (classroom_id, start_date, end_date);


-- ---------------------------------------------------------------------
-- 장소점유 세부내역의 예외적 변경(Kotlin: RoomOccupancyDeltaEntity)
--   start_date~end_date에 해당하는 occupancy의 발생분을
--   CANCEL: 취소
--   MODIFY: new_start_time/new_end_time/new_classroom_id 중 NULL이 아닌 값으로
--           원래 값을 덮어쓴다. NULL인 값은 덮어쓰지 않고 room_occupancy의 값을 그대로 쓴다.
--   * 같은 occupancy에 대한 예외 기간은 서로 겹칠 수 없다(트리거).
--   * 예외 기간은 occupancy 기간 안에 있어야 한다(트리거).
-- ---------------------------------------------------------------------
CREATE TABLE room_occupancy_delta (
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

CREATE INDEX idx_room_occupancy_delta_target    ON room_occupancy_delta (occupancy_id, start_date);
CREATE INDEX idx_room_occupancy_delta_classroom ON room_occupancy_delta (new_classroom_id);


-- ---------------------------------------------------------------------
-- 겹치는 장소사용 무시 Case
--   두 세부내역(occupancy)의 중복 경고를 사유와 함께 무시한다.
--   쌍의 중복 저장을 막기 위해 occupancy_id_1 < occupancy_id_2로 정규화한다.
-- ---------------------------------------------------------------------
CREATE TABLE suppress_duplicate_occupancy (
    occupancy_id_1 INTEGER NOT NULL REFERENCES room_occupancy (id) ON DELETE CASCADE,
    occupancy_id_2 INTEGER NOT NULL REFERENCES room_occupancy (id) ON DELETE CASCADE,
    reason         TEXT    NOT NULL CHECK (length(trim(reason)) > 0),   -- 사유메모(필수)

    PRIMARY KEY (occupancy_id_1, occupancy_id_2),
    CHECK (occupancy_id_1 < occupancy_id_2)
) STRICT;

CREATE INDEX idx_suppress_duplicate_occupancy_second ON suppress_duplicate_occupancy (occupancy_id_2);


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
       COALESCE(o.headcount, u.headcount) AS headcount,   -- 강의실에 배정한 인원. 없으면 신청의 사용인원
       u.is_pending
  FROM expanded e
  JOIN room_occupancy o ON o.id = e.occupancy_id
  JOIN room_usage     u ON u.id = o.usage_id
  LEFT JOIN room_occupancy_delta x
         ON x.occupancy_id = e.occupancy_id
        AND e.occurrence_date BETWEEN x.start_date AND x.end_date
 WHERE e.occurrence_date <= e.last_date
   AND (x.id IS NULL OR x.exception_type = 'MODIFY');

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
