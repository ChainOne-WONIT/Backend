package wonit.chainone.backend.domain.company.client;

/**
 * AI 서버 위험등급 평가 요청 본문.
 *
 * @param companyId 결과를 연결할 기업 id
 * @param stockCode 종목코드. 앞자리 0을 유지하는 6자리 문자열(예: "005930"). AI 서버가 corp_code로 매핑합니다.
 */
public record RiskAssessmentRequest(Long companyId, String stockCode) {
}
