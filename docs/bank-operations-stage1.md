# 은행 운영 API (#33)

직원 ADMIN이 다음 6개 API를 사용할 수 있다. 정상 응답은
`200 COMMON2000`이며 `isSuccess/code/message/result/error` 형식을 따른다.

| API | 파라미터와 본문 |
| --- | --- |
| `GET /api/v1/employees/companies/signups` | 선택 쿼리 `status`(쉼표로 구분한 `PENDING`, `APPROVED`, `REJECTED`), `companyName`(부분 검색). 상태 생략 시 전체. |
| `GET /api/v1/employees/companies/{companyId}/signup` | 양수 기업 ID와 필수 `reason` 쿼리. 가입 심사, 고객 문의 대응, 사후 점검 중 하나. |
| `POST /api/v1/employees/companies/{companyId}/approve` | 양수 기업 ID. 본문 없음. |
| `POST /api/v1/employees/companies/{companyId}/reject` | 양수 기업 ID. JSON 본문 `{"reason":"등록 정보 불일치"}`. 공백만 있는 사유는 허용하지 않으며 최대 255자. |
| `GET /api/v1/employees/companies/locks` | 선택 쿼리 `query`(기업명·아이디·사업자등록번호 검색), `locked`(기본값 `false`. `true`이면 잠긴 계정만). |
| `GET /api/v1/employees/logs` | 선택 쿼리 `from`, `to`(포함 날짜, `yyyy-MM-dd`), `employeeName`, `actionType`(`VIEW_EVALUATION`, `APPROVE`, `REJECT`), `target`, `size`(양의 정수). |

#33 조회와 상태 변경은 팀 ERD의 물리 컬럼명을 사용한다. 같은 기업에 대한
동시 결정은 `PENDING` 조건이 포함된 한 번의 갱신으로 처리한다.

[이슈 #33의 감사 기록 결정](https://github.com/ChainOne-WONIT/Backend/issues/33)에 따라
가입 상세는 조회 사유를 검증하고, 승인·반려는 기업의 가입 상태를 변경한다.
상세 열람과 승인·반려는 감사 로그를 생성하지 않는다. 이 결정은 명세 §3·§7·§8의
가입 감사 기록 요구에 적용된다. 반려 사유는 검증 후 저장하지 않으며 결정 이력 필드
`decidedAt`, `decidedBy`, `rejectReason`은 `null`이다.

가입 목록의 두 선택 동의는 약관 유형과 선택 여부의 판별 기준 확정 전까지
각각 `null`이다. 상세의 우편번호·상세주소·담당자·약관 필수 여부·이메일/SMS 설정도
`null`이다. 실제 약관 동의 기록과 기업 주소는 조회한다. 직원 로그의 대상은
저장된 ID와 기업명으로 표시한다.

## Swagger 수동 확인

팀 ERD 컬럼과 상태값을 사용하는 격리된 테스트 환경에서 진행한다. 실제 ADMIN
직원, REVIEWER 직원, 기업의 토큰과 서로 다른 `PENDING` 기업 두 곳을 준비한다.
검색 확인용 잠긴 기업 한 곳과 로그 조회용 기존 직원 로그가 있으면 필터까지
검증할 수 있다. 동의 값까지 확인하려면 한 기업에 연결된 약관 동의 기록도 준비한다.

1. Swagger에서 ADMIN 토큰으로 인증한다. 권한 확인은 조회 엔드포인트에서 수행한다.
   토큰 없음·무효·만료는 각각 `401 TOKEN_NOT_EXIST`, `401 TOKEN_INVALID`,
   `401 TOKEN_EXPIRED`다. REVIEWER와 기업 토큰은 `403 ACCESS_DENIED`다.
2. 가입 목록에서 `status=PENDING`으로 두 기업 ID를 얻는다. 한 기업의 상세를
   `reason=가입 심사`로 두 번 조회해 같은 기업과 응답 필드를 확인한다. 사유
   누락·미허용 값은 `400 COMMON4000`, 없는 양수 기업 ID는 `404 USER_4041`이다.
3. 첫 기업의 승인을 실행해 `APPROVED`를 확인한다. 둘째 기업의 반려는 빈
   사유로 먼저 실행해 `400 COMMON4000`을 확인한 뒤, 사유를 넣어 실행해
   `REJECTED`를 확인한다. 같은 기업을 승인 또는 반려로 다시 처리하면
   `409 SIGNUP_STATUS_CONFLICT`다. 목록의 결과 상태와 결정 이력의 `null`을 확인한다.
4. 계정 목록에서 `locked=true`와 검색어를 함께 보내 잠긴 기업을 확인한다.
   `locked`를 생략하거나 `false`로 보내면 잠금 여부로 제한하지 않는다.
5. 기존 직원 로그에 맞춰 날짜·직원명·행동값·대상 필터와 `size`를 확인한다.
   결과는 최신순이며, 검색 조건에 맞는 기록이 없으면 빈 배열이다. 가입 상세
   재조회나 승인·반려로 인한 기록은 추가되지 않는다.
6. Swagger 또는 같은 빌드의 `/v3/api-docs`에서 위 6개 메서드와 경로를
   대조한다. 저장소의 다른 API도 함께 표시될 수 있다.

#33의 SQL은 팀 ERD 물리 컬럼명(`company.company_id`, `company.business_no`,
`employee.employee_id`, `log.log_id` 등)을 기준으로 한다. H2 통합 테스트는 이
컬럼명으로 검증한다. 기존 JPA의 `id`·`business_number`만 있는 스키마에는 호환성
확인이 필요하다. 가입 감사 기록과 저장하지 않는 결정 이력·알림 설정은 수동 검증
대상에서 제외한다.
