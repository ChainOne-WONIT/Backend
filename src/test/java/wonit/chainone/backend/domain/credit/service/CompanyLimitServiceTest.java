package wonit.chainone.backend.domain.credit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.account.repository.AccountRepository;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.dto.request.LimitApplyRequest;
import wonit.chainone.backend.domain.credit.dto.response.CompanyLimitResponse;
import wonit.chainone.backend.domain.credit.dto.response.LimitApplyResponse;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;
import wonit.chainone.backend.domain.credit.exception.CompanyCreditErrorCode;
import wonit.chainone.backend.domain.credit.repository.ApplicationConsentRepository;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.order.repository.OrderFundRepository;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.TermRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@ExtendWith(MockitoExtension.class)
class CompanyLimitServiceTest {
    @Mock LimitApplicationRepository applications;
    @Mock CreditLimitRepository limits;
    @Mock OrderFundRepository orders;
    @Mock CompanyRepository companies;
    @Mock AccountRepository accounts;
    @Mock CreditInfoRepository creditInfos;
    @Mock TermRepository terms;
    @Mock ApplicationConsentRepository consents;
    @Mock GradeRepository grades;

    CompanyLimitService service;
    Company me;
    Company daehan;
    Company hanbit;
    Company sewon;
    Account account;

    @BeforeEach
    void setUp() {
        service = new CompanyLimitService(applications, limits, orders, companies, accounts, creditInfos, terms,
                consents, grades, JsonMapper.builder().build());
        me = company(3L, "동진산업(주)");
        daehan = company(7L, "대한오토(주)");
        hanbit = company(11L, "한빛오토텍(주)");
        sewon = company(12L, "세원기공(주)");
        account = Account.builder().company(me).bankCode("001").accountCode("123").build();
        ReflectionTestUtils.setField(account, "id", 5L);
    }

    @Test
    void myLimitsShowsLatestApplicationPerBuyerAndBuyersWithoutApplication() {
        LimitApplication pending = application(30L, hanbit, LimitApplicationStatus.PENDING_GUARANTEE);
        LimitApplication approved = application(22L, daehan, LimitApplicationStatus.APPROVED);
        LimitApplication oldRejected = application(10L, daehan, LimitApplicationStatus.BANK_REJECTED);
        when(applications.findAllBySupplier(3L)).thenReturn(List.of(pending, approved, oldRejected));
        CreditLimit limit = CreditLimit.builder().limitApplication(approved)
                .approvedAmount(new BigDecimal("2200000000")).usedAmount(new BigDecimal("1360000000"))
                .startDate(LocalDate.of(2026, 10, 30)).endDate(LocalDate.of(2027, 10, 30)).build();
        when(limits.findByApplicationIds(List.of(30L, 22L))).thenReturn(List.of(limit));
        when(orders.findAcceptedBuyers(3L)).thenReturn(List.of(daehan, sewon));

        List<CompanyLimitResponse> result = service.myLimits(3L);

        assertEquals(List.of(7L, 11L, 12L), result.stream().map(CompanyLimitResponse::buyerCompanyId).toList());
        assertEquals(List.of("APPROVED", "PENDING_GUARANTEE", "NONE"),
                result.stream().map(CompanyLimitResponse::status).toList());
        assertEquals(22L, result.getFirst().limitApplicationId());
        assertEquals(new BigDecimal("1360000000"), result.getFirst().usedAmount());
        assertEquals(LocalDate.of(2027, 10, 30), result.getFirst().endDate());
        assertNull(result.get(1).approvedAmount());
        assertNull(result.get(2).limitApplicationId());
        assertEquals("세원기공(주)", result.get(2).buyerCompanyName());
    }

    @Test
    void applySavesApplicationConsentsAndApplicationGrade() {
        stubValidApplication(CreditInfo.builder().company(me).hasDelinquency(false).build());
        Grade previous = Grade.builder().company(me).defaultProbability(new BigDecimal("0.012"))
                .gradeStatus(GradeStatus.STABLE).triggerType(GradeTriggerType.MONTHLY)
                .explanation("[{\"type\":\"POSITIVE\",\"message\":\"연체가 없습니다.\"}]").build();
        when(grades.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(3L)).thenReturn(Optional.of(previous));

        LimitApplyResponse result = service.apply(3L, new LimitApplyRequest(12L, 5L, List.of(6L, 7L, 6L)));

        assertEquals(33L, result.limitApplicationId());
        assertEquals(LimitApplicationStatus.SUBMITTED, result.status());
        ArgumentCaptor<LimitApplication> application = ArgumentCaptor.forClass(LimitApplication.class);
        verify(applications).saveAndFlush(application.capture());
        assertEquals(ReviewResult.PASS, application.getValue().getSystemResult());
        assertEquals(sewon, application.getValue().getBuyerCompany());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ApplicationConsent>> saved = ArgumentCaptor.forClass(List.class);
        verify(consents).saveAll(saved.capture());
        assertEquals(List.of(6L, 7L), saved.getValue().stream().map(c -> c.getTerm().getId()).toList());
        ArgumentCaptor<Grade> grade = ArgumentCaptor.forClass(Grade.class);
        verify(grades).save(grade.capture());
        assertEquals(GradeTriggerType.APPLICATION, grade.getValue().getTriggerType());
        assertEquals(GradeStatus.STABLE, grade.getValue().getGradeStatus());
        assertEquals(new BigDecimal("0.012"), grade.getValue().getDefaultProbability());
    }

    @Test
    void applyExcludesCompanyWithDelinquencyOrArrears() {
        stubValidApplication(CreditInfo.builder().company(me).hasDelinquency(true).hasTaxArrears(true).build());

        service.apply(3L, new LimitApplyRequest(12L, 5L, List.of(6L, 7L)));

        ArgumentCaptor<LimitApplication> application = ArgumentCaptor.forClass(LimitApplication.class);
        verify(applications).saveAndFlush(application.capture());
        assertEquals(ReviewResult.EXCLUDE, application.getValue().getSystemResult());
        ArgumentCaptor<Grade> grade = ArgumentCaptor.forClass(Grade.class);
        verify(grades).save(grade.capture());
        assertEquals(GradeStatus.EXCLUDED, grade.getValue().getGradeStatus());
        assertTrue(grade.getValue().getExplanation().contains("연체 기록이 있습니다."));
        assertTrue(grade.getValue().getExplanation().contains("NEGATIVE"));
    }

    @Test
    void applyWithoutPreviousGradeStartsAsWatch() {
        stubValidApplication(CreditInfo.builder().company(me).build());

        service.apply(3L, new LimitApplyRequest(12L, 5L, List.of(6L, 7L)));

        ArgumentCaptor<Grade> grade = ArgumentCaptor.forClass(Grade.class);
        verify(grades).save(grade.capture());
        assertEquals(GradeStatus.WATCH, grade.getValue().getGradeStatus());
        assertNull(grade.getValue().getDefaultProbability());
    }

    @Test
    void applyRejectsOtherCompanysAccount() {
        when(companies.findById(3L)).thenReturn(Optional.of(me));
        Account others = Account.builder().company(daehan).bankCode("001").accountCode("999").build();
        when(accounts.findById(9L)).thenReturn(Optional.of(others));

        assertError(AuthErrorCode.ACCESS_DENIED,
                () -> service.apply(3L, new LimitApplyRequest(12L, 9L, List.of(6L, 7L))));
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void applyRejectsInvalidOrMissingRequiredTerms() {
        when(companies.findById(3L)).thenReturn(Optional.of(me));
        when(accounts.findById(5L)).thenReturn(Optional.of(account));
        when(terms.findAllByActiveTrueAndTermType("LIMIT_APPLICATION")).thenReturn(applicationTerms());

        assertError(CompanyCreditErrorCode.INVALID_TERM,
                () -> service.apply(3L, new LimitApplyRequest(12L, 5L, List.of(6L, 1L))));
        assertError(CompanyCreditErrorCode.REQUIRED_TERM_NOT_AGREED,
                () -> service.apply(3L, new LimitApplyRequest(12L, 5L, List.of(7L))));
    }

    @Test
    void applyRejectsBuyerWithoutAcceptedOrderOrOpenApplication() {
        when(companies.findById(3L)).thenReturn(Optional.of(me));
        when(accounts.findById(5L)).thenReturn(Optional.of(account));
        when(terms.findAllByActiveTrueAndTermType("LIMIT_APPLICATION")).thenReturn(applicationTerms());
        LimitApplyRequest request = new LimitApplyRequest(12L, 5L, List.of(6L, 7L));

        when(orders.existsAccepted(3L, 12L)).thenReturn(false);
        assertError(CompanyCreditErrorCode.NO_ACCEPTED_ORDER, () -> service.apply(3L, request));

        when(orders.existsAccepted(3L, 12L)).thenReturn(true);
        when(applications.findBySupplierAndBuyer(3L, 12L))
                .thenReturn(List.of(application(30L, sewon, LimitApplicationStatus.REVIEWING)));
        assertError(CompanyCreditErrorCode.LIMIT_APPLICATION_IN_PROGRESS, () -> service.apply(3L, request));

        LimitApplication approved = application(22L, sewon, LimitApplicationStatus.APPROVED);
        when(applications.findBySupplierAndBuyer(3L, 12L)).thenReturn(List.of(approved));
        when(limits.findByApplicationIds(List.of(22L))).thenReturn(List.of(CreditLimit.builder()
                .limitApplication(approved).approvedAmount(BigDecimal.TEN).usedAmount(BigDecimal.ZERO)
                .startDate(LocalDate.now().minusMonths(1)).endDate(LocalDate.now().plusMonths(11)).build()));
        assertError(CompanyCreditErrorCode.LIMIT_ALREADY_APPROVED, () -> service.apply(3L, request));
        verify(applications, never()).saveAndFlush(any());
    }

    private void stubValidApplication(CreditInfo creditInfo) {
        when(companies.findById(3L)).thenReturn(Optional.of(me));
        when(companies.findById(12L)).thenReturn(Optional.of(sewon));
        when(accounts.findById(5L)).thenReturn(Optional.of(account));
        when(terms.findAllByActiveTrueAndTermType("LIMIT_APPLICATION")).thenReturn(applicationTerms());
        when(orders.existsAccepted(3L, 12L)).thenReturn(true);
        when(applications.findBySupplierAndBuyer(3L, 12L))
                .thenReturn(List.of(application(20L, sewon, LimitApplicationStatus.BANK_REJECTED)));
        when(creditInfos.findFirstByCompanyIdOrderByIdDesc(3L)).thenReturn(Optional.of(creditInfo));
        when(applications.saveAndFlush(any(LimitApplication.class))).thenAnswer(invocation -> {
            LimitApplication saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 33L);
            return saved;
        });
        when(consents.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // 6: 필수, 7: 선택
    private List<Term> applicationTerms() {
        return List.of(term(6L, true), term(7L, false));
    }

    private Term term(Long id, boolean required) {
        Term term = Term.builder().termType("LIMIT_APPLICATION").version("1").termTitle("약정 " + id)
                .active(true).required(required).build();
        ReflectionTestUtils.setField(term, "id", id);
        return term;
    }

    private LimitApplication application(Long id, Company buyer, LimitApplicationStatus status) {
        LimitApplication application = LimitApplication.builder().supplierCompany(me).buyerCompany(buyer)
                .account(account).creditInfo(CreditInfo.builder().company(me).build()).status(status).build();
        ReflectionTestUtils.setField(application, "id", id);
        return application;
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private void assertError(Object code, Executable executable) {
        GeneralException error = assertThrows(GeneralException.class, executable);
        assertEquals(code, error.getErrorCode());
    }
}
