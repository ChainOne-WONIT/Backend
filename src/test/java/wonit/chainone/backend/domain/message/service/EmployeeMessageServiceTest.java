package wonit.chainone.backend.domain.message.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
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
        reviewer = Employee.builder().employeeNumber("review01").name("김하늘").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(reviewer, "id", 7L);
        lenient().when(currentEmployee.require(jwt)).thenReturn(reviewer);
        dongjin = Company.builder().companyName("동진산업(주)").build();
        ReflectionTestUtils.setField(dongjin, "id", 4L);
    }

    @Test
    void reviewerSeesOnlyLimitApplicationsWaitingForReviewOrGuarantee() {
        LimitApplication waiting = application(31L, "LA-31", LimitApplicationStatus.SUBMITTED,
                LocalDateTime.of(2026, 11, 20, 10, 12));
        LimitApplication guarantee = application(29L, "LA-29", LimitApplicationStatus.PENDING_GUARANTEE,
                LocalDateTime.of(2026, 11, 18, 9, 0));
        when(applications.findPendingPreview(eq(List.of(LimitApplicationStatus.SUBMITTED,
                LimitApplicationStatus.REVIEWING, LimitApplicationStatus.PENDING_GUARANTEE)),
                eq(null), eq(null), eq(null), any(Pageable.class))).thenReturn(List.of(guarantee, waiting));

        List<EmployeeMessageResponse> result = service.messages(jwt);

        assertEquals(List.of("review-31", "review-29"),
                result.stream().map(EmployeeMessageResponse::messageId).toList());
        EmployeeMessageResponse review = result.getFirst();
        assertEquals("심사 대기", review.tag());
        assertEquals("LA-31 동진산업(주)", review.title());
        assertEquals("/bank/review/applications/31", review.to());
        assertFalse(review.readOnOpen());
        assertEquals("신보 심사 중", result.getLast().tag());
        assertEquals("한도 신청 · 신보 심사 중", result.getLast().detail());
        verifyNoInteractions(loans, alerts, messageLogs);
    }

    @Test
    void loanOfficerSeesAlertsPendingAndUnreadOverdueLoansLatestFirst() {
        Employee loanOfficer = Employee.builder().employeeNumber("loan01").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(loanOfficer, "id", 8L);
        when(currentEmployee.require(jwt)).thenReturn(loanOfficer);

        Loan pending = loan(14L, LocalDateTime.of(2026, 11, 21, 9, 0));
        Loan overdueRead = loan(15L, LocalDateTime.of(2026, 11, 22, 9, 0));
        Loan overdue = loan(16L, LocalDateTime.of(2026, 11, 24, 9, 0));
        when(loans.findPendingApproval(any(Pageable.class))).thenReturn(List.of(pending));
        when(loans.findByStatus(eq(LoanStatus.OVERDUE), any(Pageable.class))).thenReturn(List.of(overdueRead, overdue));
        Alert alert = Alert.builder().company(dongjin).totalScore(new BigDecimal("72.00")).reasons("지급 지연").build();
        ReflectionTestUtils.setField(alert, "id", 5L);
        ReflectionTestUtils.setField(alert, "createdAt", LocalDateTime.of(2026, 11, 25, 9, 0));
        when(alerts.findActivePreview(any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.of(alert));
        when(messageLogs.findReadMessageIds(8L)).thenReturn(List.of("overdue-15"));

        List<EmployeeMessageResponse> result = service.messages(jwt);

        assertEquals(List.of("alert-5", "overdue-16", "loan-14"),
                result.stream().map(EmployeeMessageResponse::messageId).toList());
        EmployeeMessageResponse alertMessage = result.getFirst();
        assertTrue(alertMessage.urgent());
        assertEquals("리스크 위험", alertMessage.tag());
        assertEquals("동진산업(주)", alertMessage.title());
        assertEquals("72점 · 지급 지연", alertMessage.detail());
        assertEquals("/bank/loan/alerts/5", alertMessage.to());
        assertTrue(result.get(1).readOnOpen());
        assertEquals("/bank/loan/loans/14", result.getLast().to());
        verifyNoInteractions(applications);
    }

    @Test
    void operatorSeesOnlyPendingSignups() {
        Employee operator = Employee.builder().employeeNumber("ops01").role(EmployeeRole.ADMIN).build();
        ReflectionTestUtils.setField(operator, "id", 9L);
        when(currentEmployee.require(jwt)).thenReturn(operator);
        Company applicant = Company.builder().companyName("새한정밀(주)").businessNumber("124-81-20011").build();
        ReflectionTestUtils.setField(applicant, "id", 21L);
        ReflectionTestUtils.setField(applicant, "createdAt", LocalDateTime.of(2026, 12, 1, 9, 0));
        when(companies.findByStatusOrderByCreatedAtDescIdDesc(eq(CompanyStatus.PENDING), any(Pageable.class)))
                .thenReturn(List.of(applicant));

        List<EmployeeMessageResponse> result = service.messages(jwt);

        assertEquals(1, result.size());
        EmployeeMessageResponse signup = result.getFirst();
        assertEquals("signup-21", signup.messageId());
        assertEquals("가입 승인 대기", signup.tag());
        assertEquals("새한정밀(주)", signup.title());
        assertEquals("/bank/ops/signups/21", signup.to());
        verifyNoInteractions(applications, loans, alerts, messageLogs);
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
        for (String id : List.of("review-31", "loan-14", "alert-5", "signup-21")) {
            GeneralException error = assertThrows(GeneralException.class, () -> service.read(id, jwt));
            assertEquals(MessageErrorCode.MESSAGE_NOT_READABLE, error.getErrorCode());
        }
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

    private LimitApplication application(Long id, String number, LimitApplicationStatus status,
                                         LocalDateTime createdAt) {
        LimitApplication application = mock(LimitApplication.class);
        when(application.getId()).thenReturn(id);
        when(application.getApplicationNumber()).thenReturn(number);
        when(application.getStatus()).thenReturn(status);
        when(application.getSupplierCompany()).thenReturn(dongjin);
        when(application.getCreatedAt()).thenReturn(createdAt);
        return application;
    }
}
