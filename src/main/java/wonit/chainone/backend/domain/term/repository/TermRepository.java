package wonit.chainone.backend.domain.term.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.term.entity.Term;

public interface TermRepository extends JpaRepository<Term, Long> {
    List<Term> findAllByActiveTrue();

    List<Term> findAllByActiveTrueOrderById();

    List<Term> findAllByActiveTrueAndTermTypeOrderById(String termType);
}
