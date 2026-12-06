package wonit.chainone.backend.domain.company.batch;

/** Processor가 AI 서버에서 받은 평가 결과를 Writer에 넘길 때 씁니다. */
public record RiskAssessmentResult(Long companyId, int alertCode) {
}
