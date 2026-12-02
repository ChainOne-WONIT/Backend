# 은행 운영 1차 — 가입 신청 목록·상세 조회 (#33)

## API

- `GET /api/v1/employees/companies/signups?status=PENDING,REJECTED&companyName=기업명`
- `GET /api/v1/employees/companies/{companyId}/signup?reason=가입 심사`
- 직원 ADMIN만 허용한다. 토큰의 역할과 실제 직원 계정의 역할을 함께 확인한다.
- 상세 조회 사유는 `가입 심사`, `고객 문의 대응`, `사후 점검`만 허용한다.
- 공통 응답의 result는 목록에서 배열, 상세에서 객체다. 비밀번호는 반환하지 않는다.

## 데이터 처리

- 목록은 신청일·기업 ID 내림차순이며 status 생략 시 세 상태를 모두 조회한다.
- 기업명은 포함 검색이며 `%`와 `_`도 일반 문자로 취급한다.
- 선택 동의는 현재 활성 선택 약관의 `FINANCIAL_INFO` / `CREDIT_INFO` 종류를 우선 사용한다.
  기존 데이터에서 종류 코드가 아직 정해지지 않았다면 명세의 약관 제목 접두어
  `금융거래정보 제공 동의` / `신용정보 제공 동의`로 구분한다.
  필수 약관과 미동의·미등록 약관은 선택 동의가 true인 것으로 처리하지 않는다.
- 상세의 terms는 현재 활성 약관과 해당 기업에 저장된 과거 약관 동의를 포함한다.
  필수 동의 checks는 현재 활성 필수 약관을 기준으로 계산한다.
  활성 필수 약관이 없으면 `필수 약관 없음`, ok=false다.
- `notifications`는 저장 필드가 없어 사용자 합의에 따라 null로 반환한다.
- 상세를 정상 조회할 때마다 `log`에 VIEW_EVALUATION / SUCCESS를 기록한다.
  로그 저장이 실패하면 상세 응답도 실패하며, 기록 없이 성공 응답을 보내지 않는다.
- 가입 로그는 `target_type=COMPANY_SIGNUP`, `target_id=company_id`로 구분한다.
  목록의 처리자·처리일·반려 사유는 이 대상으로 분류된 성공 승인·반려 로그에서만 읽는다.
  한도 심사 로그나 분류되지 않은 기존 로그에서 가입 처리 정보를 추정하지 않는다.
  아직 2차 승인·반려 API를 구현하지 않았으므로 처리 로그가 없는 기업의 결정 정보는 null이다.

## 스키마

- 기존 DB에는 `docs/sql/20261202_add_log_target_type.sql`을 먼저 적용한다.
  정보 스키마를 확인해 이미 있는 컬럼을 중복 추가하지 않는다.
- 기존 한도 심사 로그 writer는 target_type=null을 유지하므로 기존 기능에 영향이 없다.
- `spring.jpa.hibernate.ddl-auto=update` 환경에서는 컬럼이 자동 추가될 수 있으나,
  운영 환경의 DDL 적용 여부는 별도로 확인한다.

## Swagger 수동 테스트

### 로컬 테스트 계정·기업이 없는 경우

- 로컬 DB에서만 `docs/sql/20261202_seed_bank_operations_local.sql`을 실행한다.
  기존 데이터·비밀번호를 덮어쓰지 않으며 같은 스크립트를 다시 실행해도 중복 생성하지 않는다.
- ADMIN 아이디는 `ops_admin_33`, REVIEWER 아이디는 `ops_reviewer_33`이다.
  두 계정의 테스트 비밀번호는 `Chainone123!`이다.
- 행원 로그인 `POST /api/v1/auth/employees/login`의 Body는
  `{"loginId":"ops_admin_33","password":"Chainone123!"}`다.
- 대기·승인·반려 기업을 한 개씩 준비한다. `companyName=운영테스트`로 찾는다.
  대기기업의 활성 약관 동의도 함께 준비한다. 승인·반려는 2차 API에서 처리하므로
  이 시드에서 승인·반려 기업의 결정 로그는 생성하지 않는다.

### 확인 순서

1. ADMIN 직원으로 로그인하고 accessToken을 Authorize에 설정한다.
2. 목록을 Query 없이 실행한 뒤 `status=PENDING`, `status=PENDING,REJECTED`, companyName을 확인한다.
3. 목록에서 받은 companyId로 상세를 실행하고 reason에 `가입 심사`를 입력한다.
4. terms·checks와 notifications=null을 확인한다. 비밀번호 필드가 없어야 한다.
5. 같은 상세를 다시 조회하면 가입 대상의 조회 로그가 2개 남아야 한다.
6. reason을 생략하거나 임의의 값으로 보내면 400 COMMON4000이어야 한다.
7. 없는 양수 companyId는 404 USER_4041이어야 한다.
8. REVIEWER 또는 기업 토큰은 두 API 모두 403 ACCESS_DENIED여야 한다.
9. Authorize를 비우면 401 TOKEN_NOT_EXIST, 잘못된 토큰은 TOKEN_INVALID여야 한다.
10. 만료된 정상 서명 토큰은 TOKEN_EXPIRED여야 한다.

로그 확인 예시 (실제 조회한 기업 ID로 바꾼다):

```sql
SELECT id, company_id, employee_id, target_type, target_id,
       action_type, outcome, reason, created_at
FROM log
WHERE target_type = 'COMPANY_SIGNUP' AND company_id = 12
ORDER BY id DESC;
```
