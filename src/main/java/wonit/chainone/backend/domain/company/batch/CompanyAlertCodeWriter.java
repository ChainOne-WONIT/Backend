package wonit.chainone.backend.domain.company.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

/**
 * 평가 결과의 경보 단계 번호(정상 0 · 관심 1 · 주의 2 · 경보 3)로 company.alert_code를 갱신합니다.
 * chunk 트랜잭션 안에서 실행되므로 엔티티 값만 바꾸면 커밋할 때 UPDATE가 나갑니다(dirty checking).
 */
@Slf4j
@RequiredArgsConstructor
public class CompanyAlertCodeWriter implements ItemWriter<RiskAssessmentResult> {
    private final CompanyRepository companyRepository;

    @Override
    public void write(Chunk<? extends RiskAssessmentResult> results) {
        for (RiskAssessmentResult result : results) {
            companyRepository.findById(result.companyId()).ifPresentOrElse(
                    company -> company.updateAlertCode(result.stage().getCode()),
                    () -> log.warn("Company {} disappeared during risk assessment", result.companyId()));
        }
    }
}
