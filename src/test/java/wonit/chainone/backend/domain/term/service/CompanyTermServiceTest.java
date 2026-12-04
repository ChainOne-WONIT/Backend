package wonit.chainone.backend.domain.term.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.term.dto.response.TermConsentResponse;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.exception.TermErrorCode;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CompanyTermServiceTest {
    @Mock TermRepository termRepository;
    @Mock CompanyTermRepository companyTermRepository;
    @Mock Company company;
    @InjectMocks CompanyTermService service;

    private Term term(boolean active, Boolean required) {
        return Term.builder().termType("FINANCIAL").version("1").termTitle("금융거래정보 제공")
                .active(active).required(required).build();
    }

    @Test
    void withdrawsOptionalTerm() {
        CompanyTerm existing = CompanyTerm.builder().company(company).agreed(true).build();
        when(termRepository.findById(5L)).thenReturn(Optional.of(term(true, false)));
        when(companyTermRepository.findByCompanyIdAndTermId(1L, 5L)).thenReturn(Optional.of(existing));
        when(companyTermRepository.saveAndFlush(existing)).thenReturn(existing);

        TermConsentResponse response = service.changeConsent(1L, 5L, false);

        assertFalse(response.agreed());
        assertFalse(existing.getAgreed());
    }

    @Test
    void rejectsWhenCompanyHasNoConsentRow() {
        when(termRepository.findById(5L)).thenReturn(Optional.of(term(true, false)));
        when(companyTermRepository.findByCompanyIdAndTermId(1L, 5L)).thenReturn(Optional.empty());

        GeneralException error = assertThrows(GeneralException.class, () -> service.changeConsent(1L, 5L, true));
        assertEquals(TermErrorCode.TERM_NOT_FOUND, error.getErrorCode());
        verify(companyTermRepository, never()).saveAndFlush(any());
    }

    @Test
    void termWithoutRequiredFlagIsChangeable() {
        CompanyTerm existing = CompanyTerm.builder().company(company).agreed(true).build();
        when(termRepository.findById(5L)).thenReturn(Optional.of(term(true, null)));
        when(companyTermRepository.findByCompanyIdAndTermId(1L, 5L)).thenReturn(Optional.of(existing));
        when(companyTermRepository.saveAndFlush(existing)).thenReturn(existing);

        assertFalse(service.changeConsent(1L, 5L, false).agreed());
    }

    @Test
    void rejectsRequiredTerm() {
        when(termRepository.findById(1L)).thenReturn(Optional.of(term(true, true)));

        GeneralException error = assertThrows(GeneralException.class, () -> service.changeConsent(1L, 1L, false));
        assertEquals(TermErrorCode.REQUIRED_TERM_NOT_CHANGEABLE, error.getErrorCode());
        verify(companyTermRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsMissingOrInactiveTerm() {
        when(termRepository.findById(9L)).thenReturn(Optional.empty());
        when(termRepository.findById(8L)).thenReturn(Optional.of(term(false, false)));

        assertEquals(TermErrorCode.TERM_NOT_FOUND,
                assertThrows(GeneralException.class, () -> service.changeConsent(1L, 9L, true)).getErrorCode());
        assertEquals(TermErrorCode.TERM_NOT_FOUND,
                assertThrows(GeneralException.class, () -> service.changeConsent(1L, 8L, true)).getErrorCode());
    }
}
