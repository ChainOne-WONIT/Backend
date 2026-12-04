# 기업 회원가입 화면 연동

인증 없이 호출할 수 있는 API:

| 기능 | 요청 | 주요 응답 |
| --- | --- | --- |
| 아이디 중복확인 | `GET /api/v1/companies/signup/login-id-availability?loginId=company1` | `result.available` |
| 사업자등록번호 등록 가능 여부 | `GET /api/v1/companies/signup/business-number-availability?businessNumber=123-45-67890` | `result.available` |
| 활성 가입 약관 | `GET /api/v1/companies/signup/terms` | `result[]`: `id`, `type`, `title`, `version`, `url`, `required` |
| 업종 선택지 | `GET /api/v1/companies/signup/industries` | `result[]`: `code`, `label` |
| 가입 신청 | `POST /api/v1/companies/signup` | 가입 신청 결과 (`PENDING`) |

`available: true`는 조회 시점에 사용 가능하다는 뜻입니다. 제출 직전에 다른 가입이 완료될 수 있으므로 최종 가입 API도 중복을 다시 검사합니다.

가입 신청은 기존 필드와 함께 다음 값을 전송합니다. 업종은 화면 표시명 대신 업종 조회 API의 `code`를 사용합니다.

```json
{
  "industry": "AUTO_PARTS",
  "notificationPreferences": {
    "orderProgressEmail": true,
    "orderProgressSms": true,
    "supplyChainRiskEmail": true,
    "supplyChainRiskSms": false
  },
  "consents": [{"termId": 1, "agreed": true}]
}
```

`notificationPreferences`의 네 값은 모두 필수이며 수신 설정만 저장합니다. 실제 이메일·SMS 발송 기능은 포함하지 않습니다. `consents`에는 약관 조회 API에서 받은 ID를 사용합니다.

아이디는 영문 소문자·숫자 6~20자, 비밀번호는 영문·숫자·특수문자를 각각 포함한 공백 없는 8~20자입니다. 사업자등록번호는 숫자 10자리(또는 `000-00-00000`), 휴대폰 번호는 `010`으로 시작하는 11자리(하이픈 허용)입니다.

우편번호 검색은 프론트에서 주소 검색 서비스를 연동하고 선택한 `postalCode`, `address`를 가입 API로 보내야 합니다. 현재 저장소에는 프론트 코드와 주소 검색 서비스 연동이 없습니다. 임시 저장은 비밀번호를 제외한 화면 입력값을 브라우저 세션에 보관하는 방식으로 구현할 수 있으며, 서버의 가입 임시 저장 API는 없습니다.
