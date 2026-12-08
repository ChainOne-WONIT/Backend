package wonit.chainone.backend.domain.company.batch;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.data.domain.Pageable;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

/**
 * 평가 점수(0~100)로 company.alert_code를 갱신하고, 점수에 따라 기업의 경보를 관리합니다.
 * <ul>
 *   <li>주의 기준(40점) 이상인데 진행 중인 경보가 없으면 새 경보를 만듭니다. 근거에 AI 점수를 한 줄 남깁니다.</li>
 *   <li>주의 기준 이상이고 진행 중인 경보가 있으면 그 경보의 점수를 새 점수로 바꿉니다.</li>
 *   <li>주의 기준 미만이면 진행 중인 경보를 모두 해제합니다(이벤트로 생긴 경보 포함).</li>
 * </ul>
 * chunk 트랜잭션 안에서 실행되므로 엔티티 값만 바꾸면 커밋할 때 UPDATE가 나갑니다(dirty checking).
 */
@Slf4j
@RequiredArgsConstructor
public class CompanyAlertCodeWriter implements ItemWriter<RiskAssessmentResult> {
    static final String REASON_FORMAT = "AI 위험 평가 %d점";

    private final CompanyRepository companyRepository;
    private final AlertRepository alertRepository;

    @Override
    public void write(Chunk<? extends RiskAssessmentResult> results) {
        LocalDateTime now = LocalDateTime.now();
        for (RiskAssessmentResult result : results) {
            companyRepository.findById(result.companyId()).ifPresentOrElse(
                    company -> apply(company, result.score(), now),
                    () -> log.warn("Company {} disappeared during risk assessment", result.companyId()));
        }
    }

    private void apply(Company company, int score, LocalDateTime now) {
        company.updateAlertCode(score);
        BigDecimal totalScore = BigDecimal.valueOf(score);
        // 이벤트 등록과 겹치지 않게 진행 중인 경보를 잠그고 읽습니다.
        List<Alert> active = alertRepository.findActiveByCompanyForUpdate(company.getId(), now, Pageable.unpaged());
        if (!AlertStage.isAlert(totalScore)) {
            active.forEach(alert -> alert.end(now));
            return;
        }
        if (active.isEmpty()) {
            alertRepository.save(Alert.builder()
                    .company(company)
                    .totalScore(totalScore)
                    .reasons(REASON_FORMAT.formatted(score))
                    .build());
            return;
        }
        active.forEach(alert -> alert.changeScore(totalScore));
    }
}
