package wonit.chainone.backend.domain.credit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewReason;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewRequest;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewStatusGroup;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.ApplicationConsentRepository;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeReviewServiceTest {
    @Mock LimitApplicationRepository applications;
    @Mock GradeRepository grades;
    @Mock ApplicationConsentRepository consents;
    @Mock AlertRepository alerts;
    @Mock CreditLimitRepository limits;
    @Mock LoanRepository loans;
    @Mock LoanRepaymentRepository repayments;
    @Mock LogRepository logs;
    @Mock EmployeeRepository employees;
    @Mock CompanyRepository companies;
    @Mock CreditInfoRepository creditInfos;
    @Mock OrderRepository orders;

    EmployeeReviewService service;
    Employee reviewer;

    @BeforeEach
    void setUp() {
        service = new EmployeeReviewService(applications, grades, consents, alerts, limits,
                loans, repayments, logs, employees, companies, creditInfos, orders, "20000000000");
        reviewer = Employee.builder().employeeNumber("E7").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(reviewer, "id", 7L);
    }

    @Test
    void dashboardCombinesStatusCountsAndCapacityInWon() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(applications.countByStatusForDashboard(null, null, null)).thenReturn(List.of(
                new Object[]{LimitApplicationStatus.SUBMITTED, 2L},
                new Object[]{LimitApplicationStatus.REVIEWING, 1L},
                new Object[]{LimitApplicationStatus.BANK_REJECTED, 1L}));
        when(applications.findPendingPreview(any(), eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(List.of());
        when(alerts.findActivePreview(any(), any(Pageable.class))).thenReturn(List.of());
        when(limits.sumActiveApprovedAmount(any())).thenReturn(new BigDecimal("4600000000"));
        when(limits.sumActiveUsedAmount(any())).thenReturn(new BigDecimal("2130000000"));
        when(loans.sumExecutedPrincipal()).thenReturn(new BigDecimal("2130000000"));
        when(repayments.sumRepaidPrincipal()).thenReturn(BigDecimal.ZERO);
        when(logs.findRecentByEmployee(eq(7L), any(Pageable.class))).thenReturn(List.of());
        when(loans.countByReviewStatus(LoanReviewStatus.PENDING)).thenReturn(2L);
        when(companies.countByStatus(CompanyStatus.PENDING)).thenReturn(3L);
        when(alerts.countActiveCompanies(any())).thenReturn(2L);
        when(logs.countTodayProcessed(eq(7L), any(), any())).thenReturn(1L);

        var response = service.dashboard(null, null, null, reviewerJwt());

        assertEquals(4, response.statusCounts().total());
        assertEquals(2, response.statusCounts().submitted());
        assertEquals(1, response.statusCounts().reviewing());
        assertEquals(1, response.statusCounts().rejected());
        assertEquals(2, response.workQueueCounts().pendingLoanApprovals());
        assertEquals(3, response.workQueueCounts().pendingCompanySignups());
        assertEquals(2, response.workQueueCounts().activeRiskCompanies());
        assertEquals(1, response.workQueueCounts().processedToday());
        assertEquals(new BigDecimal("20000000000"), response.capacity().guaranteeSupplyTotal());
        assertEquals(new BigDecimal("15400000000"), response.capacity().remainingGuaranteeSupply());
        assertEquals(new BigDecimal("2130000000"), response.capacity().outstandingLoanPrincipal());
    }

    @Test
    void invalidDateRangeIsRejectedBeforeSearching() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.applications(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1),
                        null, null, null, 0, 20, reviewerJwt()));

        assertEquals(ReviewErrorCode.INVALID_DATE_RANGE, error.getErrorCode());
        verify(applications, never()).search(any(), any(), any(), any(), any());
    }

    @Test
    void approvedApplicationListContainsGradeAndLimit() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        Company applicant = company(1L, "신청기업");
        Company buyer = company(2L, "발주기업");
        Account account = Account.builder().company(applicant).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(applicant).build();
        ReflectionTestUtils.setField(creditInfo, "id", 11L);
        LimitApplication application = LimitApplication.builder()
                .supplierCompany(applicant).buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .status(LimitApplicationStatus.APPROVED).build();
        ReflectionTestUtils.setField(application, "id", 31L);
        Grade grade = Grade.builder().company(applicant).gradeStatus(GradeStatus.WATCH)
                .defaultProbability(new BigDecimal("0.094"))
                .calculatedAt(LocalDateTime.of(2026, 11, 20, 9, 0))
                .triggerType(GradeTriggerType.APPLICATION).build();
        CreditLimit limit = CreditLimit.builder().limitApplication(application)
                .approvedAmount(new BigDecimal("800000000")).usedAmount(BigDecimal.ZERO)
                .startDate(LocalDate.of(2026, 11, 20)).endDate(LocalDate.of(2027, 11, 20)).build();
        when(applications.search(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(application)));
        when(grades.findRecentForCompanies(List.of(1L))).thenReturn(List.of(grade));
        when(limits.findByLimitApplicationIdIn(List.of(31L))).thenReturn(List.of(limit));

        var response = service.applications(null, null, null, null, null, 0, 20, reviewerJwt());

        assertEquals(1, response.totalElements());
        assertEquals(31L, response.content().getFirst().limitApplicationId());
        assertEquals(new BigDecimal("0.094"), response.content().getFirst().defaultProbability());
        assertEquals(new BigDecimal("800000000"), response.content().getFirst().approvedAmount());
        assertEquals(LocalDate.of(2027, 11, 20), response.content().getFirst().endDate());
    }

    @Test
    void doneGroupSearchesOnlyFinishedStatuses() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(applications.search(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.applications(null, null, null, null, ReviewStatusGroup.DONE, 0, 20, reviewerJwt());

        verify(applications).search(any(), any(), any(),
                eq(List.of(LimitApplicationStatus.APPROVED, LimitApplicationStatus.BANK_REJECTED,
                        LimitApplicationStatus.GUARANTEE_REJECTED)),
                any(Pageable.class));
    }

    @Test
    void statusOutsideGroupReturnsEmptyPageWithoutSearching() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));

        var response = service.applications(null, null, null, LimitApplicationStatus.REVIEWING,
                ReviewStatusGroup.DONE, 0, 20, reviewerJwt());

        assertEquals(0, response.totalElements());
        verify(applications, never()).search(any(), any(), any(), any(), any());
    }

    @Test
    void viewSavesEmployeeReasonBeforeReturningDetail() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        Company applicant = company(1L, "신청기업");
        Company buyer = company(2L, "발주기업");
        Company upstream = company(3L, "상위기업");
        Order parentOrder = Order.builder().orderNumber("PO-PARENT")
                .buyer(upstream).supplier(buyer).itemName("원자재").orderAmount(new BigDecimal("200000000"))
                .build();
        ReflectionTestUtils.setField(parentOrder, "id", 40L);
        Order basisOrder = Order.builder().orderNumber("PO-1003")
                .buyer(buyer).supplier(applicant).parentOrder(parentOrder)
                .itemName("강판 절단").orderAmount(new BigDecimal("100000000"))
                .quantity(new BigDecimal("6000")).deliveryDueDate(LocalDate.of(2026, 12, 20))
                .deliveryLocation("발주기업 시흥공장").build();
        ReflectionTestUtils.setField(basisOrder, "id", 41L);
        CreditInfo creditInfo = CreditInfo.builder().company(applicant)
                .hasDelinquency(false).hasTaxArrears(false).hasRehabilitation(false)
                .hasBankruptcy(false).businessYears(5).delinquencyCount(0).build();
        ReflectionTestUtils.setField(creditInfo, "id", 11L);
        Account account = Account.builder().company(applicant).bankCode("001").accountCode("123").build();
        LimitApplication application = LimitApplication.builder()
                .supplierCompany(applicant).buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .basisOrder(basisOrder)
                .status(LimitApplicationStatus.REVIEWING).build();
        ReflectionTestUtils.setField(application, "id", 31L);
        when(applications.findDetailById(31L)).thenReturn(Optional.of(application));
        when(creditInfos.findById(11L)).thenReturn(Optional.of(creditInfo));
        when(orders.findById(41L)).thenReturn(Optional.of(basisOrder));
        when(orders.findById(40L)).thenReturn(Optional.of(parentOrder));
        when(companies.findById(3L)).thenReturn(Optional.of(upstream));
        when(companies.findById(2L)).thenReturn(Optional.of(buyer));
        when(companies.findById(1L)).thenReturn(Optional.of(applicant));
        LocalDateTime calculatedAt = LocalDateTime.of(2026, 11, 20, 9, 0);
        applicant.updateAlertCode(25); // 등급은 AI 위험평가 점수로 정한다: 40점 미만 → STABLE(안정)
        Grade grade = Grade.builder().company(applicant).gradeStatus(GradeStatus.STABLE)
                .defaultProbability(new BigDecimal("0.031")).calculatedAt(calculatedAt)
                .triggerType(GradeTriggerType.APPLICATION).explanation("정상").build();
        when(grades.findRecentForCompanies(List.of(1L))).thenReturn(List.of(grade));
        Term term = Term.builder().termType("LIMIT").version("v1")
                .termTitle("한도 약정").active(true).build();
        ReflectionTestUtils.setField(term, "id", 9L);
        ApplicationConsent consent = ApplicationConsent.builder().limitApplication(application)
                .term(term).agreedAt(LocalDateTime.of(2026, 11, 20, 10, 0)).build();
        when(consents.findByApplicationIdWithTerm(31L)).thenReturn(List.of(consent));

        var response = service.viewApplication(31L,
                new ReviewViewRequest(ReviewViewReason.LIMIT_REVIEW, "11월 신규 신청 심사"), reviewerJwt());

        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).saveAndFlush(log.capture());
        assertEquals(LogActionType.VIEW_EVALUATION, log.getValue().getActionType());
        assertEquals(31L, log.getValue().getTargetId());
        assertEquals(reviewer, log.getValue().getEmployee());
        assertEquals("LIMIT_REVIEW: 11월 신규 신청 심사", log.getValue().getReason());
        assertEquals(31L, response.limitApplicationId());
        assertEquals("신청기업", response.supplierCompanyName());
        assertEquals("123", response.account().accountCode());
        assertEquals(GradeStatus.STABLE, response.grade().gradeStatus());
        assertEquals(25, response.grade().score());
        assertEquals(40, response.grade().stableBelow());
        assertEquals(70, response.grade().excludeFrom());
        assertEquals(new BigDecimal("0.031"), response.grade().defaultProbability());
        assertEquals(1, response.consentCount());
        assertEquals(LocalDateTime.of(2026, 11, 20, 10, 0), response.consentAgreedAt());
        assertEquals(true, response.checks().getFirst().ok());
        assertEquals(null, response.checks().get(2).ok());
        assertEquals("PO-1003", response.order().orderNumber());
        assertEquals(new BigDecimal("6000"), response.order().quantity());
        assertEquals("발주기업 시흥공장", response.order().deliveryLocation());
        assertEquals("2차", response.chainTier());
        assertEquals(List.of("상위기업", "발주기업", "신청기업"),
                response.chainPath());
    }

    @Test
    void missingApplicationDoesNotCreateViewLog() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.viewApplication(99L, new ReviewViewRequest(ReviewViewReason.LIMIT_REVIEW, null),
                        reviewerJwt()));

        assertEquals(ReviewErrorCode.APPLICATION_NOT_FOUND, error.getErrorCode());
        verify(logs, never()).saveAndFlush(any());
    }

    private Jwt reviewerJwt() {
        return Jwt.withTokenValue("test").header("alg", "HS256")
                .subject("EMPLOYEE:7").claim("accountType", "EMPLOYEE")
                .claim("role", "REVIEWER").build();
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().businessNumber("1234567890").loginId("company" + id)
                .password("hash").companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }
}
