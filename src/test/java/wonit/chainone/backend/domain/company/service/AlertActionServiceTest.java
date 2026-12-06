package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.dto.response.AlertActionResponse;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.exception.LoanMonitoringErrorCode;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class AlertActionServiceTest {
    @Mock AlertRepository alerts;
    @Mock LogRepository logs;
    @Mock EmployeeResolver employeeResolver;

    AlertActionService service;
    Employee reviewer;
    Company company;
    Jwt jwt;

    @BeforeEach
    void setUp() {
        service = new AlertActionService(alerts, logs, employeeResolver);
        reviewer = Employee.builder().employeeNumber("E7").name("이도윤").role(EmployeeRole.REVIEWER).build();
        company = Company.builder().companyName("동진산업(주)").build();
        jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7").build();
        when(employeeResolver.require(jwt)).thenReturn(reviewer);
    }

    @Test
    void recordWritesAlertActionLog() {
        when(alerts.findWithCompanyById(5L)).thenReturn(Optional.of(alert(null)));
        LocalDateTime createdAt = LocalDateTime.of(2026, 11, 21, 11, 20);
        when(logs.saveAndFlush(any(Log.class))).thenAnswer(invocation -> {
            Log log = invocation.getArgument(0);
            ReflectionTestUtils.setField(log, "createdAt", createdAt);
            return log;
        });

        AlertActionResponse result = service.record(5L, " 관찰 강화 ", jwt);

        assertEquals(new AlertActionResponse(5L, "관찰 강화", "이도윤", createdAt), result);
        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).saveAndFlush(log.capture());
        assertEquals(LogActionType.ALERT_ACTION, log.getValue().getActionType());
        assertEquals("관찰 강화", log.getValue().getReason());
        assertEquals(5L, log.getValue().getTargetId());
        assertEquals(company, log.getValue().getCompany());
    }

    @Test
    void recordRejectsUnknownActionBeforeLookingUpAlert() {
        GeneralException error = assertThrows(GeneralException.class, () -> service.record(5L, "신규 대출 주의", jwt));

        assertEquals(LoanMonitoringErrorCode.INVALID_ALERT_ACTION, error.getErrorCode());
        verifyNoInteractions(alerts, logs);
    }

    @Test
    void recordRejectsMissingOrEndedAlert() {
        when(alerts.findWithCompanyById(1L)).thenReturn(Optional.empty());
        assertEquals(LoanMonitoringErrorCode.ALERT_NOT_FOUND,
                assertThrows(GeneralException.class, () -> service.record(1L, "조치 완료", jwt)).getErrorCode());

        when(alerts.findWithCompanyById(5L)).thenReturn(Optional.of(alert(LocalDateTime.now().minusDays(1))));
        assertEquals(LoanMonitoringErrorCode.ALERT_ENDED,
                assertThrows(GeneralException.class, () -> service.record(5L, "조치 완료", jwt)).getErrorCode());
        verify(logs, never()).saveAndFlush(any());
    }

    private Alert alert(LocalDateTime endAt) {
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal("62")).endAt(endAt).build();
        ReflectionTestUtils.setField(alert, "id", 5L);
        return alert;
    }
}
