package wonit.chainone.backend.domain.term.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.term.dto.response.TermListResponse;
import wonit.chainone.backend.domain.term.dto.response.TermResponse;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.TermRepository;

@Service
@RequiredArgsConstructor
public class TermService {
    private final TermRepository termRepository;

    /** 지금 쓰는(active) 약관 목록. termType이 있으면 그 종류만 돌려준다. */
    @Transactional(readOnly = true)
    public TermListResponse getTerms(String termType) {
        List<Term> terms = (termType == null || termType.isBlank())
                ? termRepository.findAllByActiveTrueOrderById()
                : termRepository.findAllByActiveTrueAndTermTypeOrderById(termType);
        return new TermListResponse(terms.stream().map(TermResponse::from).toList());
    }
}
