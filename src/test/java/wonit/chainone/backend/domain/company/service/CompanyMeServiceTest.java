package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.dto.response.CompanyMeResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.Industry;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CompanyMeServiceTest {
    @Mock CompanyRepository companyRepository;
    @Mock CompanyTermRepository companyTermRepository;
    @InjectMocks CompanyMeService service;

    private Company company() {
        Company company = Company.builder().businessNumber("1018110001").loginId("hansung")
                .companyName("한성모터스(주)").ceoName("이한성").industry(Industry.AUTO_PARTS)
                .address("경기도 화성시 우정읍 화성로 1200").contactEmail("buy@hansung.example").build();
        ReflectionTestUtils.setField(company, "id", 1L);
        return company;
    }

    private CompanyTerm consent(Long termId, String title, Boolean required, boolean agreed, LocalDateTime at) {
        Term term = Term.builder().termTitle(title).required(required).build();
        ReflectionTestUtils.setField(term, "id", termId);
        CompanyTerm companyTerm = CompanyTerm.builder().term(term).agreed(agreed).build();
        ReflectionTestUtils.setField(companyTerm, "updatedAt", at);
        return companyTerm;
    }

    @Test
    void returnsCompanyInfoAndTerms() {
        LocalDateTime at = LocalDateTime.of(2026, 3, 2, 9, 0);
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company()));
        when(companyTermRepository.findAllWithTermByCompanyId(1L)).thenReturn(List.of(
                consent(1L, "서비스 이용약관", true, true, at),
                consent(4L, "금융거래정보 제공 (경보 목적)", false, false, at)));

        CompanyMeResponse response = service.getMe(1L);

        assertEquals(1L, response.companyId());
        assertEquals("한성모터스(주)", response.companyName());
        assertEquals("1018110001", response.businessNo());
        assertEquals("자동차 부품 제조", response.industry());
        assertEquals("hansung", response.loginId());
        assertEquals(List.of(
                new CompanyMeResponse.TermItem(1L, "서비스 이용약관", true, true, at),
                new CompanyMeResponse.TermItem(4L, "금융거래정보 제공 (경보 목적)", false, false, at)),
                response.terms());
        assertNull(response.lastLoginAt());
        assertNull(response.passwordChangedAt());
    }

    @Test
    void termWithoutRequiredFlagIsShownAsOptional() {
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company()));
        when(companyTermRepository.findAllWithTermByCompanyId(1L))
                .thenReturn(List.of(consent(5L, "신용정보 제공", null, true, null)));

        assertEquals(false, service.getMe(1L).terms().get(0).required());
    }

    @Test
    void unknownCompanyFails() {
        when(companyRepository.findById(9L)).thenReturn(Optional.empty());

        GeneralException error = assertThrows(GeneralException.class, () -> service.getMe(9L));
        assertEquals(GeneralErrorCode.USER_NOT_FOUND, error.getErrorCode());
    }
}
