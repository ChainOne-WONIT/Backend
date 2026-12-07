package wonit.chainone.backend.domain.company.batch;

import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import wonit.chainone.backend.domain.company.client.AiRiskAssessmentClient;
import wonit.chainone.backend.domain.company.client.RiskAssessmentException;

/**
 * 기업의 종목코드로 AI 서버에 위험 점수를 요청하고, 점수를 경보 단계로 바꿉니다.
 * <ul>
 *   <li>성공: 점수와 단계를 Writer로 넘깁니다.</li>
 *   <li>종목코드가 6자리 숫자가 아님: AI를 호출하지 않고 건너뜁니다.</li>
 *   <li>이 기업만의 실패(422, 500, 404, 타임아웃 등): null을 돌려줘 이 기업을 건너뜁니다.
 *       기존 alert_code는 그대로 남고, Step의 filterCount에 집계됩니다.</li>
 *   <li>모델 미준비(503), 응답 규격 불일치(성공 응답에 riskScore 없음): 다른 기업도 모두 실패하므로
 *       예외를 던져 Step을 실패로 끝냅니다. 건너뛰기만 하면 아무것도 갱신되지 않은 채 Job이 성공으로 보입니다.</li>
 * </ul>
 * 실패를 skip 정책 대신 null로 거르는 이유: Spring Batch의 skip은 chunk를 롤백한 뒤 남은 기업을 다시 처리하므로
 * 같은 기업에 AI 요청이 두 번 나갈 수 있습니다.
 */
@Slf4j
@RequiredArgsConstructor
public class CompanyRiskAssessmentProcessor implements ItemProcessor<RiskAssessmentTarget, RiskAssessmentResult> {
    /** 앞자리 0을 포함한 6자리 종목코드. 0이 빠진 값을 임의로 채우지 않고 데이터 오류로 봅니다. */
    private static final Pattern STOCK_CODE = Pattern.compile("\\d{6}");

    private final AiRiskAssessmentClient aiClient;

    @Override
    public RiskAssessmentResult process(RiskAssessmentTarget target) {
        if (!STOCK_CODE.matcher(target.stockCode()).matches()) {
            log.warn("Risk assessment skipped for company {}: invalid stockCode '{}'",
                    target.companyId(), target.stockCode());
            return null;
        }
        try {
            return RiskAssessmentResult.of(target.companyId(),
                    aiClient.assess(target.companyId(), target.stockCode()));
        } catch (RiskAssessmentException exception) {
            if (exception.shouldStopJob()) {
                log.error("Risk assessment stopped at company {}: {}", target.companyId(), exception.getMessage());
                throw exception;
            }
            log.warn("Risk assessment failed for company {}: status={}, code={}",
                    target.companyId(), exception.getStatus(), exception.getCode());
            return null;
        }
    }
}
