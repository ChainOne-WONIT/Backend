package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.account.repository.AccountRepository;
import wonit.chainone.backend.domain.company.dto.request.CompanySignupRequest;
import wonit.chainone.backend.domain.company.dto.request.SignupPayoutAccount;
import wonit.chainone.backend.domain.company.dto.request.TermConsentRequest;
import wonit.chainone.backend.domain.company.dto.request.SignupNotificationPreferences;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.enums.Industry;
import wonit.chainone.backend.domain.company.exception.CompanySignupErrorCode;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CompanySignupServiceTest {
    @Mock CompanyRepository companyRepository;
    @Mock TermRepository termRepository;
    @Mock CompanyTermRepository companyTermRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AccountRepository accountRepository;
    @InjectMocks CompanySignupService service;

    @Test
    void signupStoresPendingCompanyAndConsents() {
        Term required = term(1L, true);
        Term optional = term(2L, false);
        when(termRepository.findAllByActiveTrue()).thenReturn(List.of(required, optional));
        when(passwordEncoder.encode("secret")).thenReturn("bcrypt-hash");
        when(companyRepository.saveAndFlush(any(Company.class))).thenAnswer(invocation -> {
            Company company = invocation.getArgument(0);
            ReflectionTestUtils.setField(company, "id", 5L);
            ReflectionTestUtils.setField(company, "createdAt", LocalDateTime.of(2026, 11, 30, 12, 0));
            return company;
        });

        var response = service.signup(request(List.of(
                new TermConsentRequest(1L, true), new TermConsentRequest(2L, false))));

        assertEquals(5L, response.companyId());
        assertEquals(CompanyStatus.PENDING, response.status());
        assertEquals("company1", response.loginId());
        assertEquals("테스트 기업", response.companyName());
        assertEquals("1234567890", response.businessNumber());
        assertEquals(LocalDateTime.of(2026, 11, 30, 12, 0), response.appliedAt());
        ArgumentCaptor<Company> companyCaptor = ArgumentCaptor.forClass(Company.class);
        verify(companyRepository).saveAndFlush(companyCaptor.capture());
        Company company = companyCaptor.getValue();
        assertEquals("bcrypt-hash", company.getPassword());
        assertEquals(CompanyStatus.PENDING, company.getStatus());
        assertEquals(Industry.AUTO_PARTS, company.getIndustry());
        assertEquals(true, company.getOrderProgressEmail());
        assertEquals(true, company.getOrderProgressSms());
        assertEquals(true, company.getSupplyChainRiskEmail());
        assertEquals(false, company.getSupplyChainRiskSms());
        assertFalse(company.getLocked());
        assertEquals("담당자", company.getContactName());
        assertEquals("contact@example.com", company.getContactEmail());
        assertEquals("서울특별시", company.getAddress());

        verify(companyTermRepository).saveAll(argThat(saved -> {
            var iterator = saved.iterator();
            if (!iterator.hasNext()) return false;
            CompanyTerm first = iterator.next();
            if (!iterator.hasNext()) return false;
            CompanyTerm second = iterator.next();
            return !iterator.hasNext() && first.getAgreed() && !second.getAgreed()
                    && first.getCompany() == company;
        }));
        verify(accountRepository).save(argThat(account -> "020".equals(account.getBankCode())
                && "1005-301-999999".equals(account.getAccountCode()) && account.getCompany() == company));
    }

    @Test
    void payoutAccountUsedByAnotherCompanyIsRejectedBeforeSaving() {
        when(accountRepository.existsByBankCodeAndAccountCode("020", "1005-301-999999")).thenReturn(true);

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(new TermConsentRequest(1L, true)))));

        assertEquals(CompanySignupErrorCode.PAYOUT_ACCOUNT_ALREADY_USED, error.getErrorCode());
        verify(companyRepository, never()).saveAndFlush(any());
    }

    @Test
    void duplicateLoginIdIsRejectedBeforeSaving() {
        when(companyRepository.existsByLoginId("company1")).thenReturn(true);

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(new TermConsentRequest(1L, true)))));

        assertEquals(CompanySignupErrorCode.LOGIN_ID_ALREADY_USED, error.getErrorCode());
        verify(companyRepository, never()).saveAndFlush(any());
    }

    @Test
    void businessNumberAvailabilityNormalizesHyphens() {
        when(companyRepository.existsByBusinessNumber("1234567890")).thenReturn(true);

        assertFalse(service.businessNumberAvailability("123-45-67890").available());
        verify(companyRepository).existsByBusinessNumber("1234567890");
    }

    @Test
    void passwordConfirmationMustMatch() {
        CompanySignupRequest mismatched = new CompanySignupRequest("1234567890", "company1", "secret",
                "different", "테스트 기업", "대표자", Industry.AUTO_PARTS, "12345", "서울특별시", "101호",
                "담당자", null, "01012345678", "contact@example.com", preferences(),
                List.of(new TermConsentRequest(1L, true)), payout());

        GeneralException error = assertThrows(GeneralException.class, () -> service.signup(mismatched));

        assertEquals(CompanySignupErrorCode.PASSWORD_MISMATCH, error.getErrorCode());
        verify(companyRepository, never()).saveAndFlush(any());
    }

    @Test
    void duplicateBusinessNumberIsRejectedBeforeSaving() {
        when(companyRepository.existsByBusinessNumber("1234567890")).thenReturn(true);

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(new TermConsentRequest(1L, true)))));

        assertEquals(CompanySignupErrorCode.BUSINESS_NUMBER_ALREADY_USED, error.getErrorCode());
    }

    @Test
    void formattedBusinessNumberChecksExistingDigits() {
        CompanySignupRequest formatted = new CompanySignupRequest("123-45-67890", "company1", "secret",
                "secret", "테스트 기업", "대표자", Industry.AUTO_PARTS, "12345", "서울특별시", "101호",
                "담당자", null, "01012345678", "contact@example.com", preferences(),
                List.of(new TermConsentRequest(1L, true)), payout());
        when(companyRepository.existsByBusinessNumber("1234567890")).thenReturn(true);

        GeneralException error = assertThrows(GeneralException.class, () -> service.signup(formatted));

        assertEquals(CompanySignupErrorCode.BUSINESS_NUMBER_ALREADY_USED, error.getErrorCode());
    }

    @Test
    void missingRequiredConsentIsRejected() {
        when(termRepository.findAllByActiveTrue()).thenReturn(List.of(term(1L, true), term(2L, false)));

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(new TermConsentRequest(2L, true)))));

        assertEquals(CompanySignupErrorCode.REQUIRED_TERM_NOT_AGREED, error.getErrorCode());
        verify(companyRepository, never()).saveAndFlush(any());
    }

    @Test
    void inactiveTermIsRejected() {
        when(termRepository.findAllByActiveTrue()).thenReturn(List.of(term(1L, true)));

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(
                        new TermConsentRequest(1L, true), new TermConsentRequest(9L, true)))));

        assertEquals(CompanySignupErrorCode.INVALID_TERM, error.getErrorCode());
    }

    @Test
    void duplicateConsentIsRejected() {
        when(termRepository.findAllByActiveTrue()).thenReturn(List.of(term(1L, true)));

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(
                        new TermConsentRequest(1L, true), new TermConsentRequest(1L, true)))));

        assertEquals(CompanySignupErrorCode.DUPLICATE_TERM, error.getErrorCode());
    }

    @Test
    void signupRequiresConfiguredActiveTerms() {
        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(new TermConsentRequest(1L, true)))));

        assertEquals(CompanySignupErrorCode.TERMS_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    void databaseUniquenessRaceReturnsConflict() {
        when(termRepository.findAllByActiveTrue()).thenReturn(List.of(term(1L, true)));
        when(passwordEncoder.encode("secret")).thenReturn("bcrypt-hash");
        when(companyRepository.saveAndFlush(any(Company.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.signup(request(List.of(new TermConsentRequest(1L, true)))));

        assertEquals(CompanySignupErrorCode.SIGNUP_CONFLICT, error.getErrorCode());
        verify(companyTermRepository, never()).saveAll(any());
    }

    private CompanySignupRequest request(List<TermConsentRequest> consents) {
        return new CompanySignupRequest("1234567890", "company1", "secret", "secret", "테스트 기업",
                "대표자", Industry.AUTO_PARTS, "12345", "서울특별시", "101호", "담당자", null,
                "01012345678", "contact@example.com", preferences(), consents, payout());
    }

    private SignupPayoutAccount payout() {
        return new SignupPayoutAccount("020", "1005-301-999999");
    }

    private SignupNotificationPreferences preferences() {
        return new SignupNotificationPreferences(true, true, true, false);
    }

    private Term term(Long id, boolean required) {
        Term term = Term.builder().termType("TEST").version("1").termTitle("약관")
                .active(true).required(required).build();
        ReflectionTestUtils.setField(term, "id", id);
        return term;
    }
}
