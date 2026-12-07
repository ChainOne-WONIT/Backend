-- credit_info를 ERD 기준으로 되돌린다.
-- #13에서 추가했던 base_date(정보 기준일) 칼럼은 ERD에 없으므로 삭제한다. 최신 심사 정보는 기업마다 id가 가장 큰 행이다.
-- ddl-auto=update로 base_date 칼럼이 이미 생긴 DB에서만 실행한다.
ALTER TABLE credit_info
    DROP COLUMN base_date;
