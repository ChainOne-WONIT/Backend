package wonit.chainone.backend.domain.credit.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;

public interface GradeRepository extends JpaRepository<Grade, Long> {
    List<Grade> findByCompanyIdInOrderByCalculatedAtDescIdDesc(Collection<Long> companyIds);
}
