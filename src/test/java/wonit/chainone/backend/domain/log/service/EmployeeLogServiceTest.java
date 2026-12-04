package wonit.chainone.backend.domain.log.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.dto.response.EmployeeLogResponse;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeLogServiceTest {
    @Mock LogRepository logs;
    @Mock LimitApplicationRepository applications;
    @Mock EmployeeRepository employees;

    EmployeeLogService service;
    Employee reviewer;
    Company company;

    @BeforeEach
    void setUp() {
        service = new EmployeeLogService(logs, applications, employees);
        reviewer = Employee.builder().employeeNumber("E7").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(reviewer, "id", 7L);
        company = Company.builder().companyName("동진산업(주)").build();
    }

    @Test
    void myLogsBuildsContentFromApplicationCompanyAndReason() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        LocalDateTime since = LocalDateTime.of(2026, 11, 1, 9, 0);
        Log view = log(120L, LogActionType.VIEW_EVALUATION, 31L, "LIMIT_REVIEW");
        Log viewWithDetail = log(119L, LogActionType.VIEW_EVALUATION, 31L, "CUSTOMER_INQUIRY: 재확인");
        Log approve = log(97L, LogActionType.APPROVE, 31L, null);
        Log reject = log(96L, LogActionType.REJECT, 31L, "서류 미비");
        when(logs.findMyLogs(eq(7L), eq(since), any(Pageable.class)))
                .thenReturn(List.of(view, viewWithDetail, approve, reject));
        LimitApplication application = mock(LimitApplication.class);
        when(application.getId()).thenReturn(31L);
        when(application.getApplicationNumber()).thenReturn("LA-31");
        when(applications.findAllById(Set.of(31L))).thenReturn(List.of(application));

        List<EmployeeLogResponse> result = service.myLogs(4, since, employeeJwt(7L));

        assertEquals(List.of(
                "LA-31 동진산업(주) · 심사 상세 조회 (사유: 한도 심사)",
                "LA-31 동진산업(주) · 심사 상세 조회 (사유: 고객 문의 대응 - 재확인)",
                "LA-31 동진산업(주) · 한도 심사 통과로 확정",
                "LA-31 동진산업(주) · 한도 심사 반려 (사유: 서류 미비)"),
                result.stream().map(EmployeeLogResponse::content).toList());
        assertEquals(120L, result.get(0).logId());
        assertEquals(LogActionType.VIEW_EVALUATION, result.get(0).actionType());

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(logs).findMyLogs(eq(7L), eq(since), page.capture());
        assertEquals(0, page.getValue().getPageNumber());
        assertEquals(4, page.getValue().getPageSize());
    }

    @Test
    void missingApplicationFallsBackToCompanyName() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(logs.findMyLogs(eq(7L), eq(null), any(Pageable.class)))
                .thenReturn(List.of(log(97L, LogActionType.APPROVE, 99L, null)));
        when(applications.findAllById(Set.of(99L))).thenReturn(List.of());

        List<EmployeeLogResponse> result = service.myLogs(20, null, employeeJwt(7L));

        assertEquals("동진산업(주) · 한도 심사 통과로 확정", result.get(0).content());
    }

    @Test
    void emptyLogsSkipApplicationLookup() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(logs.findMyLogs(eq(7L), eq(null), any(Pageable.class))).thenReturn(List.of());

        assertEquals(List.of(), service.myLogs(20, null, employeeJwt(7L)));
        verifyNoInteractions(applications);
    }

    @Test
    void companyTokenIsRejected() {
        Jwt companyJwt = Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("COMPANY:7").claim("accountType", "COMPANY").build();

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.myLogs(20, null, companyJwt));

        assertEquals(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED, error.getErrorCode());
        verify(logs, never()).findMyLogs(any(), any(), any());
    }

    private Log log(Long id, LogActionType actionType, Long targetId, String reason) {
        Log log = Log.builder().actionType(actionType).outcome(LogOutcome.SUCCESS)
                .reason(reason).targetId(targetId).company(company).employee(reviewer).build();
        ReflectionTestUtils.setField(log, "id", id);
        return log;
    }

    private Jwt employeeJwt(Long employeeId) {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("EMPLOYEE:" + employeeId).claim("accountType", "EMPLOYEE").build();
    }
}
