package wonit.chainone.backend.domain.company.batch;

/** Reader가 읽어 Processor에 넘기는 평가 대상 기업. */
public record RiskAssessmentTarget(Long companyId, String stockCode) {
}
