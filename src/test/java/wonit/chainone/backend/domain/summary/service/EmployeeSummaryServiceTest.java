package wonit.chainone.backend.domain.summary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.summary.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.OperationSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.ReviewSummaryResponse;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeSummaryServiceTest {
    @Mock LimitApplicationRepository applications;
    @Mock LoanRepository loans;
    @Mock AlertRepository alerts;
    @Mock CompanyRepository companies;
    @Mock CreditLimitRepository limits;
    @Mock LogRepository logs;
    @Mock EmployeeRepository employees;

    @Test
    void reviewSummaryHasCommonCountsWithKoditPendingAndTodayDone() {
        stubCommon();
        when(applications.countByStatus(LimitApplicationStatus.PENDING_GUARANTEE)).thenReturn(1L);
        LocalDate today = LocalDate.now();
        when(logs.countTodayProcessed(7L, today.atStartOfDay(), today.plusDays(1).atStartOfDay()))
                .thenReturn(4L);

        ReviewSummaryResponse result = service("20000000000").review(employeeJwt(7L));

        assertEquals(today, result.asOf());
        assertEquals(new ReviewSummaryResponse.Counts(2, 3, 2, 2, 1, 4), result.counts());
        assertEquals(new ReviewSummaryResponse.Product(
                new BigDecimal("20000000000"), new BigDecimal("4600000000")), result.product());
    }

    @Test
    void loanSummaryHasCautionCompaniesAndLoanBalance() {
        stubCommon();
        when(alerts.countActiveCompaniesWithScoreAtLeast(any(LocalDateTime.class), eq(new BigDecimal("50"))))
                .thenReturn(1L);
        when(loans.sumOutstandingLoanAmount()).thenReturn(new BigDecimal("2130000000"));

        LoanSummaryResponse result = service("20000000000").loan(employeeJwt(7L));

        assertEquals(new LoanSummaryResponse.Counts(2, 3, 2, 2, 1), result.counts());
        assertEquals(new LoanSummaryResponse.Product(new BigDecimal("20000000000"),
                new BigDecimal("4600000000"), new BigDecimal("2130000000")), result.product());
    }

    @Test
    void operationSummaryHasLoanBalanceAndRemainingGuarantee() {
        stubCommon();
        when(loans.sumOutstandingLoanAmount()).thenReturn(new BigDecimal("2130000000"));

        OperationSummaryResponse result = service("20000000000").operation(employeeJwt(7L));

        assertEquals(new OperationSummaryResponse.Counts(2, 3, 2, 2), result.counts());
        assertEquals(new BigDecimal("2130000000"), result.product().loanBalanceSum());
        assertEquals(new BigDecimal("15400000000"), result.product().remainingGuarantee());
    }

    @Test
    void guaranteeValuesAreNullWhenNotConfigured() {
        stubCommon();
        when(loans.sumOutstandingLoanAmount()).thenReturn(BigDecimal.ZERO);

        OperationSummaryResponse result = service("").operation(employeeJwt(7L));

        assertNull(result.product().guaranteeTotal());
        assertNull(result.product().remainingGuarantee());
        assertEquals(new BigDecimal("4600000000"), result.product().approvedLimitSum());
    }

    @Test
    void companyTokenIsDenied() {
        Jwt companyJwt = Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("COMPANY:7").claim("accountType", "COMPANY").build();
        EmployeeSummaryService service = service("");

        GeneralException error = assertThrows(GeneralException.class, () -> service.loan(companyJwt));
        assertEquals(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED, error.getErrorCode());
        verifyNoInteractions(applications, loans, alerts, companies, limits, logs);
    }

    @Test
    void unknownEmployeeIsDenied() {
        when(employees.findById(99L)).thenReturn(Optional.empty());

        assertThrows(GeneralException.class, () -> service("").review(employeeJwt(99L)));
    }

    private void stubCommon() {
        Employee reviewer = Employee.builder().employeeNumber("E7").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(reviewer, "id", 7L);
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(companies.countByStatus(CompanyStatus.PENDING)).thenReturn(2L);
        when(applications.countByStatusIn(anyList())).thenReturn(3L);
        when(loans.countByStatus(LoanStatus.REQUESTED)).thenReturn(2L);
        when(alerts.countActiveCompanies(any(LocalDateTime.class))).thenReturn(2L);
        when(limits.sumActiveApprovedAmount(any(LocalDate.class))).thenReturn(new BigDecimal("4600000000"));
    }

    private EmployeeSummaryService service(String guaranteeTotal) {
        return new EmployeeSummaryService(applications, loans, alerts, companies, limits, logs, employees,
                guaranteeTotal);
    }

    private Jwt employeeJwt(Long employeeId) {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("EMPLOYEE:" + employeeId).claim("accountType", "EMPLOYEE").build();
    }
}
