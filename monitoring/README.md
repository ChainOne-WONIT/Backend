# 백엔드 모니터링 (Prometheus + Grafana)

| 무엇을 | 어디서 가져오나 |
| --- | --- |
| 직원 조회·처리 기록 (건수, 직원별, 최근 기록, 실패 기록) | Grafana가 서비스 DB의 `log` 테이블을 직접 읽음 |
| API 요청 수·에러율·p95 응답 시간, JVM 메모리, DB 커넥션 풀 | 백엔드 `/actuator/prometheus` → Prometheus |
| 실시간 조회·처리 건수 `chainone_employee_actions_total{category, action, outcome}` | log 저장 시 함께 올라가는 지표 → Prometheus |

조회 = `VIEW_EVALUATION`(상세 조회), 처리 = 그 외 승인·반려·보류·조치 등. 공지(`NOTICE`)와 알림 읽음(`READ_MESSAGE`)은 뺍니다.

## 실행

1. 백엔드를 띄웁니다. 지표는 관리용 포트 `8081`(`MANAGEMENT_PORT`)에서만 열립니다.
   이 포트는 외부(로드밸런서·보안그룹)에 열지 말고 Prometheus만 접근하게 합니다.
2. Grafana가 `log` 테이블을 읽을 읽기 전용 DB 계정을 만듭니다 (`.env.example` 주석 참고).
3. 이 폴더에서:
   ```
   cp .env.example .env   # 값 채우기
   docker compose up -d
   ```
4. http://localhost:3000 → ChainOne 폴더 → "ChainOne 백엔드 모니터링"

서버에 배포한 백엔드를 보려면 `prometheus/prometheus.yml`의 `targets`를 그 서버의 내부 주소:8081로 바꿉니다.

## 참고

- `log.created_at`은 한국 시간(KST)으로 저장됩니다. Grafana DB 세션은 UTC로 두고, 대시보드 쿼리에서 `CONVERT_TZ`로 바꿔 읽습니다.
- `chainone_employee_actions_total`은 서버 메모리의 카운터라 재시작하면 0부터 다시 셉니다. 누적·과거 건수는 log 테이블 패널을 보세요.
