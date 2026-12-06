package wonit.chainone.backend.domain.company.batch;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.springframework.batch.infrastructure.item.ItemReader;
import org.springframework.data.domain.PageRequest;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

/**
 * 평가 대상 기업 id를 하나씩 돌려줍니다.
 * 내부에서는 마지막으로 읽은 id 다음부터 pageSize개씩 가져옵니다(keyset 페이지 조회).
 * 상태를 가지므로 Step 실행마다 새로 만들어야 합니다(@StepScope).
 */
public class CompanyIdItemReader implements ItemReader<Long> {
    private final CompanyRepository companyRepository;
    private final CompanyStatus targetStatus;
    private final int pageSize;
    private final Deque<Long> buffer = new ArrayDeque<>();
    private long lastId = 0;
    private boolean exhausted = false;

    public CompanyIdItemReader(CompanyRepository companyRepository, CompanyStatus targetStatus, int pageSize) {
        this.companyRepository = companyRepository;
        this.targetStatus = targetStatus;
        this.pageSize = pageSize;
    }

    /** @return 다음 기업 id, 더 없으면 null (Spring Batch는 null을 읽기 종료로 봅니다) */
    @Override
    public Long read() {
        if (buffer.isEmpty() && !exhausted) {
            List<Long> ids = companyRepository.findIdsForRiskAssessment(
                    targetStatus, lastId, PageRequest.of(0, pageSize));
            if (ids.isEmpty()) {
                exhausted = true;
            } else {
                buffer.addAll(ids);
                lastId = ids.getLast();
            }
        }
        return buffer.poll();
    }
}
