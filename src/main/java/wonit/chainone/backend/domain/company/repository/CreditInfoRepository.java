package wonit.chainone.backend.domain.company.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

public interface CreditInfoRepository extends JpaRepository<CreditInfo, Long> {
    // 스냅샷은 수정하지 않고 쌓이기만 하므로 id 역순이 최신순이다.
    List<CreditInfo> findTop2ByCompanyIdOrderByIdDesc(Long companyId);
}
