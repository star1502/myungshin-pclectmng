-- =====================================================================
--  스키마 5 → 6 : 신청서 작성자(applicant_name)를 사용자(user_name)와 따로 적는다.
-- =====================================================================
--  * 사용자는 실제로 쓰는 사람(정규수업·신청서의 담당 교수 등), 신청서 작성자는 신청서를 낸 사람이다.
--  * 이미 있는 신청은 작성자를 비워 둔다. schema.sql 에서도 맨 뒤 열이라 열 순서가 같다.
ALTER TABLE room_usage ADD COLUMN applicant_name TEXT CHECK (applicant_name IS NULL OR length(trim(applicant_name)) > 0);

PRAGMA user_version = 6;
