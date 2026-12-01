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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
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
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeReviewServiceTest {
    @Mock LimitApplicationRepository applications;
    @Mock GradeRepository grades;
    @Mock AlertRepository alerts;
    @Mock CreditLimitRepository limits;
    @Mock LoanRepository loans;
    @Mock LoanRepaymentRepository repayments;
    @Mock LogRepository logs;
    @Mock EmployeeRepository employees;
    @Mock CompanyRepository companies;

    EmployeeReviewService service;
    Employee reviewer;

    @BeforeEach
    void setUp() {
        service = new EmployeeReviewService(applications, grades, alerts, limits,
                loans, repayments, logs, employees, companies, "20000000000");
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
                        null, null, 0, 20, reviewerJwt()));

        assertEquals(ReviewErrorCode.INVALID_DATE_RANGE, error.getErrorCode());
        verify(applications, never()).search(any(), any(), any(), any(), any());
    }

    @Test
    void viewSavesEmployeeReasonBeforeReturningDetail() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        Company applicant = company(1L, "신청기업");
        Company buyer = company(2L, "발주기업");
        CreditInfo creditInfo = CreditInfo.builder().company(applicant).build();
        ReflectionTestUtils.setField(creditInfo, "id", 11L);
        Account account = Account.builder().company(applicant).bankCode("001").accountCode("123").build();
        LimitApplication application = LimitApplication.builder()
                .supplierCompany(applicant).buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .status(LimitApplicationStatus.REVIEWING).build();
        ReflectionTestUtils.setField(application, "id", 31L);
        when(applications.findDetailById(31L)).thenReturn(Optional.of(application));

        var response = service.viewApplication(31L,
                new ReviewViewRequest(ReviewViewReason.LIMIT_REVIEW, "11월 신규 신청 심사"), reviewerJwt());

        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).saveAndFlush(log.capture());
        assertEquals(LogActionType.VIEW_EVALUATION, log.getValue().getActionType());
        assertEquals(31L, log.getValue().getTargetId());
        assertEquals(reviewer, log.getValue().getEmployee());
        assertEquals("LIMIT_REVIEW: 11월 신규 신청 심사", log.getValue().getReason());
        assertEquals(application.getApplicationNumber(), response.applicationNumber());
        assertEquals("신청기업", response.applicant().companyName());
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
