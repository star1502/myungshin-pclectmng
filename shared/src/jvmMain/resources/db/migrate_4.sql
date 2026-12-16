-- =====================================================================
--  스키마 3 → 4 : room_occupancy 의 요일을 요일 하나(day_of_week 1~7)에서 요일 묶음(days)으로 바꾼다.
-- =====================================================================
--  * days 는 월요일부터 일요일까지 7글자이고 쓰는 요일은 '1' 이다 (예: 매주 화·목 = '0101000').
--    옛 행은 요일 하나짜리 묶음이 된다 (화 = '0100000').
--  * 같은 장소사용에서 기간·강의실·시간이 같은 세부내역은 한 행으로 모은다 (매주 화 + 매주 목 → 매주 화·목).
--    모은 행의 id 는 그중 가장 작은 id 이고, 날짜별 변경·취소(room_occupancy_delta)와
--    중복 무시(overlap_ignore)는 그 행으로 옮긴다.
--  * 모으면 사용 날짜나 중복 경고가 달라지는 묶음은 모으지 않고 요일 하나짜리 행으로 둔다.
--      - 같은 요일이 두 행 이상 있다 (같은 일정이 두 번 들어간 경우).
--      - 변경·취소의 기간에 같은 묶음의 다른 요일이 들어 있다 — 모으면 그 요일에도 걸린다.
--      - 같은 묶음의 두 행에 걸린 변경·취소의 기간이 서로 겹친다 — 한 세부내역의 예외 기간은 겹칠 수 없다.
--      - 다른 세부내역과의 중복이 일부만 무시되어 있다 — 모으면 무시가 나머지 요일의 중복에도 걸린다.
--  * room_occupancy 를 새로 만들어 옮기므로 외래 키를 끈 채로 실행해야 한다 (migrate_3.sql 참고).
--    room_occupancy 를 참조하는 트리거와 뷰는 지웠다가 다시 만든다. 아래 정의는 스키마 4 시점의 schema.sql 과 같다.
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1) 묶음과 모으지 않을 묶음 — 옛 뷰로 중복을 계산하므로 뷰를 지우기 전에 한다.
-- ---------------------------------------------------------------------

-- 행마다 묶음 번호(묶음에서 가장 작은 id)
CREATE TEMP TABLE mig_occupancy AS
SELECT id,
       day_of_week,
       min(id) OVER (PARTITION BY usage_id, start_date, end_date, classroom_id, start_time, end_time) AS grp
  FROM room_occupancy;

CREATE TEMP TABLE mig_keep (grp INTEGER PRIMARY KEY);

-- 같은 요일이 두 행 이상
INSERT OR IGNORE INTO mig_keep
SELECT grp FROM mig_occupancy GROUP BY grp HAVING count(DISTINCT day_of_week) < count(*);

-- 변경·취소의 기간에 같은 묶음의 다른 요일이 들어 있다
--   (기간 시작일부터 그 요일까지의 일수 <= 기간 일수)
INSERT OR IGNORE INTO mig_keep
SELECT a.grp
  FROM room_occupancy_delta x
  JOIN mig_occupancy a ON a.id = x.occupancy_id
  JOIN mig_occupancy b ON b.grp = a.grp AND b.id <> a.id
 WHERE (b.day_of_week - ((CAST(strftime('%w', x.start_date) AS INTEGER) + 6) % 7 + 1) + 7) % 7
           <= julianday(x.end_date) - julianday(x.start_date);

-- 같은 묶음의 두 행에 걸린 변경·취소의 기간이 겹친다
INSERT OR IGNORE INTO mig_keep
SELECT a.grp
  FROM room_occupancy_delta x
  JOIN mig_occupancy a ON a.id = x.occupancy_id
  JOIN room_occupancy_delta y ON y.start_date <= x.end_date AND x.start_date <= y.end_date
  JOIN mig_occupancy b ON b.id = y.occupancy_id AND b.grp = a.grp AND b.id <> a.id;

-- 다른 세부내역과의 중복이 일부만 무시되어 있다.
--   두 묶음 사이의 쌍(실제로 겹치는 쌍 + 무시 기록이 있는 쌍)이 모두 무시되었거나 모두 무시되지 않았을 때만 모은다.
WITH pair (id1, id2) AS (
    SELECT a.occupancy_id, b.occupancy_id
      FROM v_effective_occupancy a
      JOIN v_effective_occupancy b
        ON b.classroom_id    = a.classroom_id
       AND b.occurrence_date = a.occurrence_date
       AND b.occupancy_id    > a.occupancy_id
       AND b.start_time      < a.end_time
       AND a.start_time      < b.end_time
    UNION
    SELECT occupancy_id_1, occupancy_id_2 FROM overlap_ignore
),
mixed (g1, g2) AS (
    SELECT min(a.grp, b.grp), max(a.grp, b.grp)
      FROM pair p
      JOIN mig_occupancy a ON a.id = p.id1
      JOIN mig_occupancy b ON b.id = p.id2
      LEFT JOIN overlap_ignore i ON i.occupancy_id_1 = p.id1 AND i.occupancy_id_2 = p.id2
     WHERE a.grp <> b.grp
     GROUP BY 1, 2
    HAVING count(i.occupancy_id_1) NOT IN (0, count(*))
)
INSERT OR IGNORE INTO mig_keep
SELECT g1 FROM mixed UNION SELECT g2 FROM mixed;

-- 옛 id → 새 id
CREATE TEMP TABLE mig_map AS
SELECT o.id AS old_id,
       CASE WHEN k.grp IS NULL THEN o.grp ELSE o.id END AS new_id
  FROM mig_occupancy o
  LEFT JOIN mig_keep k ON k.grp = o.grp;


-- ---------------------------------------------------------------------
-- 2) room_occupancy 를 참조하는 뷰·트리거를 지우고 테이블을 새로 만든다.
-- ---------------------------------------------------------------------

DROP VIEW IF EXISTS v_conflict;
DROP VIEW IF EXISTS v_effective_occupancy;
DROP TRIGGER IF EXISTS trg_occupancy_within_usage_insert;
DROP TRIGGER IF EXISTS trg_occupancy_within_usage_update;
DROP TRIGGER IF EXISTS trg_usage_period_update;
DROP TRIGGER IF EXISTS trg_occupancy_period_update;
DROP TRIGGER IF EXISTS trg_occupancy_time_update;
DROP TRIGGER IF EXISTS trg_delta_validate_insert;
DROP TRIGGER IF EXISTS trg_delta_validate_update;

CREATE TABLE room_occupancy_new (
    id           INTEGER PRIMARY KEY,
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
    -- (days 를 두 번 이어 붙여 start_date 의 요일 자리부터 기간 일수만큼 잘라 낸 곳에 '1' 이 있는지 본다)
    CHECK (
        instr(substr(days || days,
                     (CAST(strftime('%w', start_date) AS INTEGER) + 6) % 7 + 1,
                     CAST(julianday(end_date) - julianday(start_date) AS INTEGER) + 1),
              '1') > 0
    )
) STRICT;

INSERT INTO room_occupancy_new (id, usage_id, days, start_date, end_date, classroom_id, start_time, end_time)
SELECT m.new_id,
       o.usage_id,
       max(o.day_of_week = 1) || max(o.day_of_week = 2) || max(o.day_of_week = 3) || max(o.day_of_week = 4) ||
       max(o.day_of_week = 5) || max(o.day_of_week = 6) || max(o.day_of_week = 7),
       o.start_date, o.end_date, o.classroom_id, o.start_time, o.end_time
  FROM room_occupancy o
  JOIN mig_map m ON m.old_id = o.id
 GROUP BY m.new_id;

DROP TABLE room_occupancy;
ALTER TABLE room_occupancy_new RENAME TO room_occupancy;

CREATE INDEX idx_room_occupancy_usage     ON room_occupancy (usage_id);
CREATE INDEX idx_room_occupancy_classroom ON room_occupancy (classroom_id, start_date, end_date);


-- ---------------------------------------------------------------------
-- 3) 변경·취소와 중복 무시를 모은 행으로 옮긴다.
--    한 행으로 모인 두 세부내역 사이의 무시 기록은 버린다 (같은 세부내역끼리는 겹치지 않는다).
--    여러 무시 기록이 한 쌍으로 모이면 사유를 ' / ' 로 잇는다.
-- ---------------------------------------------------------------------

UPDATE room_occupancy_delta
   SET occupancy_id = (SELECT new_id FROM mig_map WHERE old_id = room_occupancy_delta.occupancy_id)
 WHERE occupancy_id IN (SELECT old_id FROM mig_map WHERE new_id <> old_id);

CREATE TEMP TABLE mig_ignore AS
SELECT id1, id2, group_concat(reason, ' / ') AS reason
  FROM (SELECT DISTINCT min(a.new_id, b.new_id) AS id1, max(a.new_id, b.new_id) AS id2, i.reason
          FROM overlap_ignore i
          JOIN mig_map a ON a.old_id = i.occupancy_id_1
          JOIN mig_map b ON b.old_id = i.occupancy_id_2
         WHERE a.new_id <> b.new_id)
 GROUP BY id1, id2;

DELETE FROM overlap_ignore;
INSERT INTO overlap_ignore (occupancy_id_1, occupancy_id_2, reason)
SELECT id1, id2, reason FROM mig_ignore;

DROP TABLE mig_ignore;
DROP TABLE mig_map;
DROP TABLE mig_keep;
DROP TABLE mig_occupancy;


-- ---------------------------------------------------------------------
-- 4) 트리거와 뷰를 다시 만든다.
-- ---------------------------------------------------------------------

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

-- 예외 기간/시각 검증 (INSERT)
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

-- 예외 기간/시각 검증 (UPDATE)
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


-- 실제 점유 발생분: 반복 규칙을 날짜별로 펼치고 예외(취소/변경)를 적용한 결과.
--   * 취소된 장소사용(is_canceled = 1)과 CANCEL 예외에 해당하는 날짜는 제외된다.
--   * 승인 대기(is_pending = 1) 건은 포함하되 플래그로 구분한다.
--   주간/전체 사용현황표는 이 뷰를 classroom_id + 날짜 범위로 조회해 만든다.
--   day_of_week 는 그 날짜의 요일이다 (1=월 … 7=일).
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


PRAGMA user_version = 4;
