package wonit.chainone.backend.domain.credit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.dto.request.GuaranteeResultRequest;
import wonit.chainone.backend.domain.credit.dto.response.GuaranteeResultResponse;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.GuaranteeErrorCode;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@ExtendWith(MockitoExtension.class)
class GuaranteeResultServiceTest {
    @Mock LimitApplicationRepository applications;
    @Mock CreditLimitRepository limits;
    @Mock LogRepository logs;
    @Mock EmployeeRepository employees;

    Employee reviewer;
    Company supplier;
    Jwt jwt;

    @BeforeEach
    void setUp() {
        reviewer = Employee.builder().employeeNumber("E7").name("이도윤").role(EmployeeRole.REVIEWER).build();
        supplier = Company.builder().companyName("청운테크(주)").build();
        ReflectionTestUtils.setField(supplier, "id", 3L);
        jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7")
                .claim("accountType", "EMPLOYEE").build();
    }

    @Test
    void approvalCreatesCreditLimitAndWritesApproveLog() {
        GuaranteeResultService service = service("");
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        LimitApplication application = application(LimitApplicationStatus.PENDING_GUARANTEE);
        when(applications.findForGuarantee(29L)).thenReturn(Optional.of(application));
        when(limits.save(any(CreditLimit.class))).thenAnswer(invocation -> {
            CreditLimit saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 12L);
            return saved;
        });
        LocalDate start = LocalDate.now();
        LocalDate end = start.plusYears(1).minusDays(1);

        GuaranteeResultResponse result = service.record(29L, new GuaranteeResultRequest(true,
                new BigDecimal("500000000"), start, end, null), jwt);

        assertEquals(new GuaranteeResultResponse(29L, LimitApplicationStatus.APPROVED, 12L,
                new BigDecimal("500000000"), start, end), result);
        assertEquals(LimitApplicationStatus.APPROVED, application.getStatus());
        ArgumentCaptor<CreditLimit> limit = ArgumentCaptor.forClass(CreditLimit.class);
        verify(limits).save(limit.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(limit.getValue().getUsedAmount()));
        assertEquals(application, limit.getValue().getLimitApplication());
        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).save(log.capture());
        assertEquals(LogActionType.APPROVE, log.getValue().getActionType());
        assertEquals(29L, log.getValue().getTargetId());
        assertEquals(supplier, log.getValue().getCompany());
        assertEquals(reviewer, log.getValue().getEmployee());
    }

    @Test
    void approvalDefaultsStartDateToToday() {
        GuaranteeResultService service = service("");
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(applications.findForGuarantee(29L)).thenReturn(Optional.of(application(LimitApplicationStatus.PENDING_GUARANTEE)));
        when(limits.save(any(CreditLimit.class))).thenAnswer(invocation -> invocation.getArgument(0));

        GuaranteeResultResponse result = service.record(29L, new GuaranteeResultRequest(true,
                new BigDecimal("500000000"), null, LocalDate.now().plusYears(1), null), jwt);

        assertEquals(LocalDate.now(), result.startDate());
    }

    @Test
    void rejectionChangesStatusAndKeepsReason() {
        GuaranteeResultService service = service("");
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        LimitApplication application = application(LimitApplicationStatus.PENDING_GUARANTEE);
        when(applications.findForGuarantee(29L)).thenReturn(Optional.of(application));

        GuaranteeResultResponse result = service.record(29L,
                new GuaranteeResultRequest(false, null, null, null, " 보증 한도 초과 "), jwt);

        assertEquals(LimitApplicationStatus.GUARANTEE_REJECTED, result.status());
        assertNull(result.creditLimitId());
        assertEquals(LimitApplicationStatus.GUARANTEE_REJECTED, application.getStatus());
        verify(limits, never()).save(any());
        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).save(log.capture());
        assertEquals(LogActionType.REJECT, log.getValue().getActionType());
        assertEquals("보증 한도 초과", log.getValue().getReason());
    }

    @Test
    void approvalRequiresAmountAndValidEndDate() {
        GuaranteeResultService service = service("");
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        LocalDate today = LocalDate.now();

        assertInvalid(service, new GuaranteeResultRequest(true, null, null, today.plusYears(1), null));
        assertInvalid(service, new GuaranteeResultRequest(true, BigDecimal.ZERO, null, today.plusYears(1), null));
        assertInvalid(service, new GuaranteeResultRequest(true, BigDecimal.TEN, null, null, null));
        assertInvalid(service, new GuaranteeResultRequest(true, BigDecimal.TEN, today.plusDays(10), today.plusDays(5), null));
        assertInvalid(service, new GuaranteeResultRequest(true, BigDecimal.TEN, today.minusYears(2), today.minusDays(1), null));
        verifyNoInteractions(applications, limits, logs);
    }

    @Test
    void missingOrNotPendingApplicationIsRejected() {
        GuaranteeResultService service = service("");
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(applications.findForGuarantee(1L)).thenReturn(Optional.empty());
        assertEquals(GuaranteeErrorCode.LIMIT_APPLICATION_NOT_FOUND, assertThrows(GeneralException.class,
                () -> service.record(1L, new GuaranteeResultRequest(false, null, null, null, null), jwt)).getErrorCode());

        LimitApplication approved = application(LimitApplicationStatus.APPROVED);
        when(applications.findForGuarantee(29L)).thenReturn(Optional.of(approved));
        assertEquals(GuaranteeErrorCode.NOT_PENDING_GUARANTEE, assertThrows(GeneralException.class,
                () -> service.record(29L, new GuaranteeResultRequest(false, null, null, null, null), jwt)).getErrorCode());
        assertEquals(LimitApplicationStatus.APPROVED, approved.getStatus());
        verify(logs, never()).save(any());
    }

    @Test
    void approvalBeyondGuaranteeSupplyTotalIsRejected() {
        GuaranteeResultService service = service("20000000000");
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        LimitApplication application = application(LimitApplicationStatus.PENDING_GUARANTEE);
        when(applications.findForGuarantee(29L)).thenReturn(Optional.of(application));
        when(limits.sumActiveApprovedAmount(LocalDate.now())).thenReturn(new BigDecimal("19600000000"));

        GeneralException error = assertThrows(GeneralException.class, () -> service.record(29L,
                new GuaranteeResultRequest(true, new BigDecimal("500000000"), null, LocalDate.now().plusYears(1), null), jwt));

        assertEquals(GuaranteeErrorCode.GUARANTEE_SUPPLY_EXCEEDED, error.getErrorCode());
        assertEquals(LimitApplicationStatus.PENDING_GUARANTEE, application.getStatus());
        verify(limits, never()).save(any());
    }

    @Test
    void onlyReviewerEmployeeCanRecord() {
        GuaranteeResultService service = service("");
        Employee admin = Employee.builder().employeeNumber("A1").name("관리자").role(EmployeeRole.ADMIN).build();
        when(employees.findById(7L)).thenReturn(Optional.of(admin));
        GuaranteeResultRequest request = new GuaranteeResultRequest(false, null, null, null, null);

        assertEquals(AuthErrorCode.ACCESS_DENIED, assertThrows(GeneralException.class,
                () -> service.record(29L, request, jwt)).getErrorCode());

        Jwt companyToken = Jwt.withTokenValue("token").header("alg", "HS256").subject("COMPANY:7")
                .claim("accountType", "COMPANY").build();
        assertEquals(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED, assertThrows(GeneralException.class,
                () -> service.record(29L, request, companyToken)).getErrorCode());
        verifyNoInteractions(applications, limits, logs);
    }

    private void assertInvalid(GuaranteeResultService service, GuaranteeResultRequest request) {
        assertEquals(GeneralErrorCode.INVALID_PARAMETER,
                assertThrows(GeneralException.class, () -> service.record(29L, request, jwt)).getErrorCode());
    }

    private GuaranteeResultService service(String supplyTotal) {
        return new GuaranteeResultService(applications, limits, logs, employees, supplyTotal);
    }

    private LimitApplication application(LimitApplicationStatus status) {
        Company buyer = Company.builder().companyName("대한오토(주)").build();
        ReflectionTestUtils.setField(buyer, "id", 8L);
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("1").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        ReflectionTestUtils.setField(creditInfo, "id", 1L);
        LimitApplication application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                .account(account).creditInfo(creditInfo).status(status).build();
        ReflectionTestUtils.setField(application, "id", 29L);
        return application;
    }
}
