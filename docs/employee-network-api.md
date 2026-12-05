# 행원 내부망 확인 API

`GET /api/v1/auth/employees/network`는 로그인 전에 호출하며 인증 헤더가 필요하지 않습니다. 서버가 확인한 접속 IP가 허용 대역에 속하면 `allowed: true`를 반환합니다. 허용 대역이 설정되지 않으면 모든 접속에 `allowed: false`를 반환합니다.

## 운영 설정

- `EMPLOYEE_INTERNAL_NETWORK_CIDRS`: 은행 내부망의 실제 CIDR 목록. 쉼표로 구분합니다. 예: `10.12.0.0/16,2001:db8:12::/48` (예시는 실제 허용 대역이 아닙니다).
- `EMPLOYEE_TRUSTED_PROXY_CIDRS`: 애플리케이션 앞에서 `X-Forwarded-For`를 전달하는 신뢰 가능한 프록시의 CIDR 목록. 프록시가 없으면 설정하지 않습니다.
- `EMPLOYEE_INTERNAL_NETWORK_NAME`: 응답의 `networkName`. 기본값은 `우리은행 내부망`입니다.

프록시의 연결 IP가 신뢰 대역에 있을 때만 `X-Forwarded-For`를 읽습니다. 여러 프록시를 거친 경우 서버 쪽부터 역순으로 확인하여 첫 비신뢰 IP를 접속 IP로 사용합니다. 프록시는 외부 클라이언트가 보낸 전달 헤더를 제거하거나 덮어쓰도록 설정해야 합니다.

이 API는 로그인 화면의 내부망 표시 및 차단에 사용합니다. 실제 로그인 경로의 접근 제한이 필요한 경우에는 별도 서버 보안 정책이 필요합니다.
