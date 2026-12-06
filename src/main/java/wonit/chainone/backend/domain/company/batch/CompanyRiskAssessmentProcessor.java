package wonit.chainone.backend.domain.company.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import wonit.chainone.backend.domain.company.client.AiRiskAssessmentClient;
import wonit.chainone.backend.domain.company.client.RiskAssessmentException;

/**
 * 기업 id로 AI 서버에 위험등급 평가를 요청합니다.
 * <ul>
 *   <li>성공: 평가 결과를 Writer로 넘깁니다.</li>
 *   <li>이 기업만의 실패(422, 500, 404, 타임아웃 등): null을 돌려줘 이 기업을 건너뜁니다.
 *       기존 alert_code는 그대로 남고, Step의 filterCount에 집계됩니다.</li>
 *   <li>모델 미준비(503): 다른 기업도 모두 실패하므로 예외를 던져 Step을 실패로 끝냅니다.</li>
 * </ul>
 * 실패를 skip 정책 대신 null로 거르는 이유: Spring Batch의 skip은 chunk를 롤백한 뒤 남은 기업을 다시 처리하므로
 * 같은 기업에 AI 요청이 두 번 나갈 수 있습니다.
 */
@Slf4j
@RequiredArgsConstructor
public class CompanyRiskAssessmentProcessor implements ItemProcessor<Long, RiskAssessmentResult> {
    private final AiRiskAssessmentClient aiClient;

    @Override
    public RiskAssessmentResult process(Long companyId) {
        try {
            return new RiskAssessmentResult(companyId, aiClient.assess(companyId));
        } catch (RiskAssessmentException exception) {
            if (exception.isModelNotReady()) {
                throw exception;
            }
            log.warn("Risk assessment failed for company {}: status={}, code={}",
                    companyId, exception.getStatus(), exception.getCode());
            return null;
        }
    }
}
