package wonit.chainone.backend.domain.log.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.log.entity.Log;

public interface LogRepository extends JpaRepository<Log, Long> {
}
