package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.springframework.data.domain.Pageable;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.dto.request.CompanyEventRequest;
import wonit.chainone.backend.domain.company.dto.response.CompanyEventResponse;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CompanyEvent;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;
import wonit.chainone.backend.domain.company.exception.LoanMonitoringErrorCode;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyEventRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CompanyEventServiceTest {
    @Mock CompanyEventRepository events;
    @Mock CompanyRepository companies;
    @Mock AlertRepository alerts;
    @Mock LogRepository logs;
    @Mock EmployeeResolver employeeResolver;

    CompanyEventService service;
    Employee reviewer;
    Company company;
    Jwt jwt;

    @BeforeEach
    void setUp() {
        service = new CompanyEventService(events, companies, alerts, logs, employeeResolver);
        reviewer = Employee.builder().employeeNumber("E7").name("이도윤").role(EmployeeRole.REVIEWER).build();
        company = Company.builder().companyName("한성모터스(주)").build();
        ReflectionTestUtils.setField(company, "id", 1L);
        jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7").build();
    }

    @Test
    void eventsSearchesTrimmedCompanyName() {
        when(employeeResolver.require(jwt)).thenReturn(reviewer);
        CompanyEvent event = event(CompanyEventType.CREDIT_RATING_DOWNGRADED);
        when(events.search("청운")).thenReturn(List.of(event));

        List<CompanyEventResponse> result = service.events("  청운 ", jwt);

        assertEquals(1, result.size());
        assertEquals("이도윤", result.getFirst().employeeName());
    }

    @Test
    void searchCompaniesTrimsKeywordAndUsesDigitsOnlyForNumberInput() {
        when(employeeResolver.require(jwt)).thenReturn(reviewer);

        service.searchCompanies("  청운 ", jwt);
        verify(companies).searchEventTargets(eq(wonit.chainone.backend.domain.company.enums.CompanyStatus.APPROVED),
                eq("청운"), eq(""), any(Pageable.class));

        service.searchCompanies("124-81", jwt);
        verify(companies).searchEventTargets(eq(wonit.chainone.backend.domain.company.enums.CompanyStatus.APPROVED),
                eq("124-81"), eq("12481"), any(Pageable.class));

        service.searchCompanies(null, jwt);
        verify(companies).searchEventTargets(eq(wonit.chainone.backend.domain.company.enums.CompanyStatus.APPROVED),
                eq(""), eq(""), any(Pageable.class));
    }

    @Test
    void scoredEventAddsWeightToActiveAlertAndWritesLog() {
        stubRegister();
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal("45")).reasons("대금 지연").build();
        when(alerts.findActiveByCompanyForUpdate(eq(1L), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(alert));

        CompanyEventResponse result = service.register(new CompanyEventRequest(1L, CompanyEventType.TAX_ARREARS,
                LocalDate.of(2026, 11, 30)), jwt);

        assertEquals(4L, result.companyEventId());
        assertEquals(CompanyEventType.TAX_ARREARS, result.eventType());
        assertEquals(0, new BigDecimal("75").compareTo(alert.getTotalScore()));
        assertEquals("대금 지연\n이벤트: 체납 (2026-11-30)", alert.getReasons());
        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).save(log.capture());
        assertEquals(LogActionType.REGISTER_EVENT, log.getValue().getActionType());
        assertEquals(4L, log.getValue().getTargetId());
        assertEquals(company, log.getValue().getCompany());
    }

    @Test
    void scoredEventIsCappedAt100() {
        stubRegister();
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal("90")).build();
        when(alerts.findActiveByCompanyForUpdate(eq(1L), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(alert));

        service.register(new CompanyEventRequest(1L, CompanyEventType.CREDIT_RATING_DOWNGRADED,
                LocalDate.of(2026, 11, 30)), jwt);

        assertEquals(0, new BigDecimal("100").compareTo(alert.getTotalScore()));
        assertEquals("이벤트: 신용등급 하락 (2026-11-30)", alert.getReasons());
    }

    @Test
    void immediateEventCreatesAlertAtAlertStageWhenNoneActive() {
        stubRegister();
        when(alerts.findActiveByCompanyForUpdate(eq(1L), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of());
        when(alerts.save(any(Alert.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.register(new CompanyEventRequest(1L, CompanyEventType.DISHONORED,
                LocalDate.of(2026, 11, 30)), jwt);

        ArgumentCaptor<Alert> created = ArgumentCaptor.forClass(Alert.class);
        verify(alerts).save(created.capture());
        assertEquals(0, new BigDecimal("70").compareTo(created.getValue().getTotalScore()));
        assertEquals(company, created.getValue().getCompany());
    }

    @Test
    void eventCreatesNewAlertWhenLockedAlertWasEndedMeanwhile() {
        stubRegister();
        Alert ended = Alert.builder().company(company).totalScore(new BigDecimal("50")).build();
        ended.end(LocalDateTime.now().minusSeconds(1));
        when(alerts.findActiveByCompanyForUpdate(eq(1L), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(ended));
        when(alerts.save(any(Alert.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.register(new CompanyEventRequest(1L, CompanyEventType.TAX_ARREARS,
                LocalDate.of(2026, 11, 30)), jwt);

        ArgumentCaptor<Alert> created = ArgumentCaptor.forClass(Alert.class);
        verify(alerts).save(created.capture());
        assertEquals(0, new BigDecimal("30").compareTo(created.getValue().getTotalScore()));
        assertEquals(0, new BigDecimal("50").compareTo(ended.getTotalScore()));
        assertEquals(null, ended.getReasons());
    }

    @Test
    void immediateEventKeepsHigherScore() {
        stubRegister();
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal("80")).build();
        when(alerts.findActiveByCompanyForUpdate(eq(1L), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(alert));

        service.register(new CompanyEventRequest(1L, CompanyEventType.REHABILITATION,
                LocalDate.of(2026, 11, 30)), jwt);

        assertEquals(0, new BigDecimal("80").compareTo(alert.getTotalScore()));
    }

    @Test
    void mergedEventDoesNotTouchAlert() {
        stubRegister();

        service.register(new CompanyEventRequest(1L, CompanyEventType.MERGED, LocalDate.of(2026, 11, 30)), jwt);

        verifyNoInteractions(alerts);
    }

    @Test
    void registerRejectsFutureDateAndMissingCompany() {
        when(employeeResolver.require(jwt)).thenReturn(reviewer);
        GeneralException future = assertThrows(GeneralException.class, () -> service.register(
                new CompanyEventRequest(1L, CompanyEventType.TAX_ARREARS, LocalDate.now().plusDays(1)), jwt));
        assertEquals(LoanMonitoringErrorCode.OCCURRED_ON_IN_FUTURE, future.getErrorCode());

        when(companies.findById(99L)).thenReturn(Optional.empty());
        GeneralException missing = assertThrows(GeneralException.class, () -> service.register(
                new CompanyEventRequest(99L, CompanyEventType.TAX_ARREARS, LocalDate.now()), jwt));
        assertEquals(LoanMonitoringErrorCode.COMPANY_NOT_FOUND, missing.getErrorCode());
        verify(events, never()).saveAndFlush(any());
    }

    private void stubRegister() {
        when(employeeResolver.require(jwt)).thenReturn(reviewer);
        when(companies.findById(1L)).thenReturn(Optional.of(company));
        when(events.saveAndFlush(any(CompanyEvent.class))).thenAnswer(invocation -> {
            CompanyEvent saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 4L);
            return saved;
        });
    }

    private CompanyEvent event(CompanyEventType type) {
        CompanyEvent event = CompanyEvent.builder().company(company).employee(reviewer).eventType(type)
                .occurredOn(LocalDate.of(2026, 11, 8)).build();
        ReflectionTestUtils.setField(event, "id", 2L);
        return event;
    }
}
