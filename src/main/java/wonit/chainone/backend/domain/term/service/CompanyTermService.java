package wonit.chainone.backend.domain.term.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.term.dto.response.TermConsentResponse;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.exception.TermErrorCode;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class CompanyTermService {
    private final TermRepository termRepository;
    private final CompanyTermRepository companyTermRepository;

    /** 선택 약관의 동의를 바꾼다. 필수 약관은 바꿀 수 없다. */
    @Transactional
    public TermConsentResponse changeConsent(Long companyId, Long termId, boolean agreed) {
        Term term = termRepository.findById(termId)
                .filter(found -> Boolean.TRUE.equals(found.getActive()))
                .orElseThrow(() -> new GeneralException(TermErrorCode.TERM_NOT_FOUND));
        if (Boolean.TRUE.equals(term.getRequired())) {
            throw new GeneralException(TermErrorCode.REQUIRED_TERM_NOT_CHANGEABLE);
        }
        CompanyTerm companyTerm = companyTermRepository.findByCompanyIdAndTermId(companyId, termId)
                .orElseThrow(() -> new GeneralException(TermErrorCode.TERM_NOT_FOUND));
        companyTerm.changeAgreed(agreed);
        // updatedAt은 flush 시점에 채워지므로 바로 읽기 위해 즉시 저장한다.
        CompanyTerm saved = companyTermRepository.saveAndFlush(companyTerm);
        return new TermConsentResponse(term.getId(), saved.getAgreed(), saved.getUpdatedAt());
    }
}
