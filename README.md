<div align="center">

# 🔗 ChainOne

### 발주부터 자금 조달, 심사와 위험 모니터링까지 연결하는 기업 금융 서비스


![체인원 대표 이미지](./docs/images/chainone 대표화면.jpg)

**기업의 거래 흐름과 은행의 여신 업무를 하나의 체인으로 이어 주는 서비스입니다.**


</div>

<br/>

## 📖 서비스 소개

ChainOne은 기업의 **발주 → 납품 → 대금 지급** 과정을 기록하고, 그 거래를 바탕으로 **여신 한도 신청과 대출**을 처리하는 기업 금융 서비스입니다. 기업은 거래 현황과 자금 정보를 확인하고, 은행 직원은 가입 심사, 한도 심사, 대출 승인 및 위험 기업 모니터링 업무를 수행합니다.

이 저장소는 ChainOne의 **백엔드 API**를 담고 있습니다. 은행 업무 데이터와 거래 데이터를 별도 MySQL 데이터베이스에서 관리하며, AI 서버의 기업 위험 평가 결과를 배치 작업으로 반영합니다.

<br/>

## ✨ 주요 기능

| 영역 | 기능 |
| --- | --- |
| 🏢 **기업 계정** | 회원가입, 약관 동의, 기업·행원 로그인, JWT 기반 권한 관리, 행원 내부망 확인 |
| 📦 **거래 관리** | 거래처 조회, 발주 등록·수락·반려·취소, 납품·수령 확인, 대금 지급·입금 확인 |
| 💰 **기업 금융** | 여신 한도 신청·재신청, 발주 기반 대출 신청, 한도·대출·상환 현황 조회 |
| 🏦 **은행 업무** | 기업 가입 승인·반려, 신용정보 조회·등록, 한도 심사·보증 결과 처리, 대출 승인·보류·반려 |
| 🚨 **위험 모니터링** | 기업 경보·이벤트·대금 현황 조회, 경보 조치 기록, AI 위험 점수의 정기 갱신 |
| 📊 **운영 지원** | 행원 대시보드·업무 요약, 공지·알림, 업무 로그, Prometheus·Grafana 모니터링 |

<br/>

## 🛠 기술 스택

| 구분 | 기술 |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1.2, Spring Web MVC, Spring Data JPA, Spring Security, Spring Batch, Gradle |
| 인증·API | JWT, Spring OAuth2 Resource Server, Bean Validation, Swagger UI / OpenAPI |
| 데이터 | MySQL 8.0, 서비스 DB·거래 DB 분리 |
| 관측·배포 | Spring Actuator, Micrometer, Prometheus, Grafana, Docker, GitHub Actions CI |

<br/>

## 🏗 아키텍처

```mermaid
flowchart LR
    C[기업 사용자] --> API[ChainOne 백엔드 API]
    E[은행 직원] --> API
    API --> S[(서비스 DB<br/>기업·여신·대출·로그)]
    API --> T[(거래 DB<br/>발주·납품·대금·신용정보)]
    B[Spring Batch<br/>기업 위험 평가] --> S
    B --> AI[AI 위험 평가 서버]
    API --> M[Actuator / Prometheus]
    M --> G[Grafana]
```

서비스 DB와 거래 DB는 각각 별도의 데이터 소스와 트랜잭션 관리자를 사용합니다. 위험 평가 배치는 활성화한 인스턴스에서만 스케줄에 따라 실행하며, 결과를 기업 경보 등급에 반영합니다.

<br/>

## 🚀 로컬 실행

### 준비물

- JDK 21
- MySQL 8.0의 서비스 DB와 거래 DB
- 두 DB에 필요한 스키마 및 Spring Batch 메타 테이블

다음 환경 변수를 설정한 뒤 저장소 루트에서 실행합니다. `JWT_SECRET`은 UTF-8 기준 **32바이트 이상**이어야 합니다.

| 환경 변수 | 설명 |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | 서비스 DB 접속 정보 |
| `TRADE_DB_URL`, `TRADE_DB_USERNAME`, `TRADE_DB_PASSWORD` | 거래 DB 접속 정보 |
| `JWT_SECRET` | JWT 서명 키 |
| `AI_SERVER_BASE_URL`, `AI_SERVER_TOKEN` | AI 위험 평가 서버 연동 시 사용 |
| `AI_RISK_ASSESSMENT_ENABLED` | 위험 평가 배치 활성화. 기본값 `false` |
| `AI_RISK_ASSESSMENT_CRON` | 배치 실행 시각. 기본값 `0 0 3 * * *` |

```powershell
./gradlew.bat bootRun
```

실행 후 API 문서는 [Swagger UI](http://localhost:8080/swagger-ui/index.html)에서 확인할 수 있습니다. 배치 운영 및 DB 전환 방법은 [dual-db-rollout.md](docs/sql/dual-db-rollout.md)를 참고하세요.

<br/>

## 📚 주요 API

도메인별 대표 API를 정리했습니다. 전체 엔드포인트와 요청·응답 형식은 [Swagger UI](http://localhost:8080/swagger-ui/index.html)에서 확인할 수 있습니다.

<details>
<summary><strong>📖 도메인별 상세 API 명세 (펼쳐보기)</strong></summary>

### 인증 (`/api/v1/auth`)

- `POST /companies/login` · `POST /employees/login` — 기업·행원 로그인 및 JWT 발급
- `GET /employees/network` — 행원 내부망 접속 여부 확인
- `POST /logout` — 로그아웃

### 기업 가입·계정 (`/api/v1/companies`)

- `GET /signup/login-id-availability` · `GET /signup/business-number-availability` — 아이디·사업자등록번호 중복 확인
- `GET /signup/terms` · `GET /signup/industries` — 가입 약관·업종 조회
- `POST /signup` — 기업 회원가입
- `GET /me` · `PATCH /password` — 기업 정보 조회·비밀번호 변경

### 발주·거래 (`/api/v1/companies`)

- `GET /counterparties` · `GET /counterparties/search` — 거래처 목록·검색
- `GET /orders` · `GET /orders/{orderId}` — 발주 목록·상세 조회
- `POST /orders` · `POST /orders/{orderId}/accept` — 발주 등록·수락
- `POST /orders/{orderId}/deliveries` · `POST /orders/{orderId}/deliveries/confirm` — 납품 등록·수령 확인
- `POST /orders/{orderId}/payments` · `POST /orders/{orderId}/payments/confirm` — 대금 지급 등록·입금 확인

### 기업 자금·대출 (`/api/v1/companies`)

- `GET /fund` — 자금 현황 조회
- `POST /limit-applications` · `POST /limit-applications/reapply` — 여신 한도 신청·재신청
- `GET /orders/{orderId}/loan` · `POST /orders/{orderId}/loans` — 발주별 대출 조회·신청
- `POST /loans/{loanId}/increase` — 대출 증액 신청

### 행원 심사 (`/api/v1/employees`)

- `GET /companies/signups` · `GET /companies/{companyId}/signup` — 기업 가입 신청 목록·상세 조회
- `POST /companies/{companyId}/approve` · `POST /companies/{companyId}/reject` — 기업 가입 승인·반려
- `GET /review/dashboard` · `GET /review/applications` — 심사 대시보드·신청 목록 조회
- `POST /review/applications/{applicationId}/decision` — 한도 심사 결정
- `POST /loans/{id}/approve` · `POST /loans/{id}/hold` — 대출 승인·보류

### 행원 모니터링·운영 (`/api/v1/employees`)

- `GET /alerts` · `GET /alerts/{id}` — 기업 위험 경보 목록·상세 조회
- `POST /alerts/{id}/actions` — 경보 조치 기록
- `GET /company-events` · `GET /orders/payments` — 기업 이벤트·대금 현황 조회
- `GET /summary/review` · `GET /summary/loan` · `GET /summary/operation` — 업무별 요약 조회
- `GET /messages` · `POST /messages/{id}/read` — 행원 알림 조회·읽음 처리

</details>

<br/>

## 🌿 협업 규칙

| 구분 | 규칙 |
| --- | --- |
| 브랜치 | Issue 생성 후 `feature/12-schedule-generation`처럼 `타입/이슈번호-설명` 형식으로 분기 |
| 커밋 | `feat: 기능 설명 (#12)` 형식 |
| PR | 작업 브랜치 → `develop`, 배포 시 `develop` → `main` |
| CI | `develop`·`main` 대상 PR에서 Gradle 테스트 및 실행 JAR 빌드 |

자세한 내용은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요.

<br/>

## 📁 저장소 구조

```text
backend/
├── src/main/java/wonit/chainone/backend/
│   ├── domain/       # 인증, 기업, 거래, 여신, 대출, 행원 업무 등
│   └── global/       # 보안, DB 설정, 공통 응답·예외, 모니터링
├── src/main/resources/application.yaml
├── src/test/         # 단위·통합 테스트
├── docs/             # API·DB 운영 문서
├── monitoring/       # Prometheus·Grafana 설정
├── .github/workflows/ci.yml
└── CONTRIBUTING.md
```

<br/>

## 👥 팀

[ChainOne-WONIT GitHub 조직](https://github.com/ChainOne-WONIT) 