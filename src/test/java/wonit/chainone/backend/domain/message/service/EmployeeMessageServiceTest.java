package wonit.chainone.backend.domain.message.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.CurrentEmployeeProvider;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanQueryRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.log.repository.MessageLogRepository;
import wonit.chainone.backend.domain.message.dto.response.EmployeeMessageResponse;
import wonit.chainone.backend.domain.message.exception.MessageErrorCode;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeMessageServiceTest {
    @Mock LimitApplicationRepository applications;
    @Mock LoanQueryRepository loans;
    @Mock AlertRepository alerts;
    @Mock MessageLogRepository messageLogs;
    @Mock LogRepository logs;
    @Mock CurrentEmployeeProvider currentEmployee;
    @Mock OrderRepository orders;
    @Mock CompanyRepository companies;

    EmployeeMessageService service;
    Jwt jwt = mock(Jwt.class);
    Employee reviewer;
    Company dongjin;

    @BeforeEach
    void setUp() {
        service = new EmployeeMessageService(applications, loans, alerts, messageLogs, logs,
                currentEmployee, orders, companies);
        reviewer = Employee.builder().employeeNumber("E7").name("김하늘").build();
        ReflectionTestUtils.setField(reviewer, "id", 7L);
        lenient().when(currentEmployee.require(jwt)).thenReturn(reviewer);
        dongjin = Company.builder().companyName("동진산업(주)").build();
        ReflectionTestUtils.setField(dongjin, "id", 4L);
    }

    @Test
    void messagesCombineSourcesSkipReadOnesAndSortLatestFirst() {
        LimitApplication application = mock(LimitApplication.class);
        when(application.getId()).thenReturn(31L);
        when(application.getApplicationNumber()).thenReturn("LA-31");
        when(application.getSupplierCompany()).thenReturn(dongjin);
        when(application.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 11, 20, 10, 12));
        when(applications.findPendingPreview(any(), eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(List.of(application));

        Loan pending = loan(14L, LocalDateTime.of(2026, 11, 21, 9, 0));
        Loan overdueRead = loan(15L, LocalDateTime.of(2026, 11, 22, 9, 0));
        Loan overdue = loan(16L, LocalDateTime.of(2026, 11, 24, 9, 0));
        when(loans.findPendingApproval(any(Pageable.class))).thenReturn(List.of(pending));
        when(loans.findByStatus(eq(LoanStatus.OVERDUE), any(Pageable.class))).thenReturn(List.of(overdueRead, overdue));

        Alert alert = Alert.builder().company(dongjin).totalScore(new BigDecimal("62")).reasons("지급 지연").build();
        ReflectionTestUtils.setField(alert, "id", 5L);
        ReflectionTestUtils.setField(alert, "createdAt", LocalDateTime.of(2026, 11, 25, 9, 0));
        when(alerts.findActivePreview(any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.of(alert));

        Log notice = notice(3L, "경보 단계 기준 변경\n주의 기준 45점 → 50점", LocalDateTime.of(2026, 11, 23, 9, 0));
        Log readNotice = notice(2L, "점검 안내", LocalDateTime.of(2026, 11, 19, 9, 0));
        when(messageLogs.findNotices()).thenReturn(List.of(notice, readNotice));
        when(messageLogs.findReadMessageIds(7L)).thenReturn(List.of("overdue-15", "notice-2"));

        List<EmployeeMessageResponse> result = service.messages(jwt);

        assertEquals(List.of("alert-5", "overdue-16", "notice-3", "loan-14", "review-31"),
                result.stream().map(EmployeeMessageResponse::messageId).toList());
        EmployeeMessageResponse alertMessage = result.getFirst();
        assertTrue(alertMessage.urgent());
        assertEquals("기업 경보 경보", alertMessage.title());
        assertEquals("동진산업(주) · 지급 지연", alertMessage.detail());
        EmployeeMessageResponse noticeMessage = result.get(2);
        assertEquals("경보 단계 기준 변경", noticeMessage.title());
        assertEquals("주의 기준 45점 → 50점", noticeMessage.detail());
        assertTrue(noticeMessage.readOnOpen());
        EmployeeMessageResponse review = result.getLast();
        assertEquals("LA-31 동진산업(주)", review.detail());
        assertEquals("/bank/review/applications/31", review.to());
        assertEquals(false, review.readOnOpen());
    }

    @Test
    void readingNoticeSavesReadLogOnce() {
        when(messageLogs.existsNotice(3L)).thenReturn(true);
        when(messageLogs.existsRead(7L, "notice-3")).thenReturn(false);

        service.read("notice-3", jwt);

        ArgumentCaptor<Log> saved = ArgumentCaptor.forClass(Log.class);
        verify(logs).save(saved.capture());
        assertEquals(LogActionType.READ_MESSAGE, saved.getValue().getActionType());
        assertEquals(LogOutcome.SUCCESS, saved.getValue().getOutcome());
        assertEquals("notice-3", saved.getValue().getReason());
        assertEquals(3L, saved.getValue().getTargetId());
        assertEquals(reviewer, saved.getValue().getEmployee());
    }

    @Test
    void readingAlreadyReadMessageDoesNotSaveAgain() {
        when(loans.existsByIdAndStatus(16L, LoanStatus.OVERDUE)).thenReturn(true);
        when(messageLogs.existsRead(7L, "overdue-16")).thenReturn(true);

        service.read("overdue-16", jwt);

        verify(logs, never()).save(any());
    }

    @Test
    void actionMessagesCannotBeMarkedRead() {
        GeneralException error = assertThrows(GeneralException.class, () -> service.read("review-31", jwt));
        assertEquals(MessageErrorCode.MESSAGE_NOT_READABLE, error.getErrorCode());
        verify(logs, never()).save(any());
    }

    @Test
    void unknownOrMissingMessagesAreNotFound() {
        when(messageLogs.existsNotice(99L)).thenReturn(false);

        for (String id : List.of("notice-99", "unknown-1", "notice-abc", "notice-0")) {
            GeneralException error = assertThrows(GeneralException.class, () -> service.read(id, jwt));
            assertEquals(MessageErrorCode.MESSAGE_NOT_FOUND, error.getErrorCode());
        }
        verify(logs, never()).save(any());
    }

    private Loan loan(Long id, LocalDateTime createdAt) {
        Order order = mock(Order.class);
        lenient().when(order.getSupplierId()).thenReturn(4L);
        lenient().when(orders.findById(100L)).thenReturn(Optional.of(order));
        lenient().when(companies.findById(4L)).thenReturn(Optional.of(dongjin));
        Loan loan = mock(Loan.class);
        lenient().when(loan.getId()).thenReturn(id);
        lenient().when(loan.getOrderId()).thenReturn(100L);
        lenient().when(loan.getCreatedAt()).thenReturn(createdAt);
        return loan;
    }

    private Log notice(Long id, String reason, LocalDateTime createdAt) {
        Log log = Log.builder().actionType(LogActionType.NOTICE).outcome(LogOutcome.SUCCESS)
                .reason(reason).employee(reviewer).build();
        ReflectionTestUtils.setField(log, "id", id);
        ReflectionTestUtils.setField(log, "createdAt", createdAt);
        return log;
    }
}
