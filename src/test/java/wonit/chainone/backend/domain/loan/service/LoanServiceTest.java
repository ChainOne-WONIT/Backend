package wonit.chainone.backend.domain.loan.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.dto.response.LoanDetailResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.LoanErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {
    @Mock LoanRepository loanRepository;
    @Mock GradeRepository gradeRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock LogRepository logRepository;
    @Mock OrderRepository orderRepository;
    @Mock CompanyRepository companyRepository;
    @InjectMocks LoanService service;

    private final Company supplier = company(902L, "청운테크(주)");
    private final Company buyer = company(901L, "에이스정밀(주)");
    private Order order;

    @Test
    void listWithoutStatusSearchesEveryStatus() {
        Loan loan = loan(14L, LoanStatus.REQUESTED);
        when(loanRepository.search(EnumSet.allOf(LoanStatus.class))).thenReturn(List.of(loan));
        stubListLookups();

        List<LoanSummaryResponse> result = service.getLoans(null, " ", null);

        assertEquals(1, result.size());
        LoanSummaryResponse response = result.get(0);
        assertEquals(14L, response.loanId());
        assertEquals("청운테크(주)", response.companyName());
        assertEquals(1002L, response.orderId());
        assertEquals("PO-1002", response.orderNumber());
        assertEquals("브래킷 도금", response.itemName());
        assertEquals("에이스정밀(주)", response.buyerCompanyName());
        assertEquals(new BigDecimal("320000000"), response.loanAmount());
        assertEquals(LoanStatus.REQUESTED, response.status());
        assertNull(response.loanExecutionDate());
    }

    @Test
    void listParsesCommaSeparatedStatusesAndFilters() {
        Loan loan = loan(14L, LoanStatus.REQUESTED);
        when(loanRepository.search(EnumSet.of(LoanStatus.REQUESTED, LoanStatus.HOLD))).thenReturn(List.of(loan));
        stubListLookups();

        assertEquals(1, service.getLoans("requested, HOLD,", "  청운 ", 902L).size());
        assertEquals(0, service.getLoans("requested, HOLD,", "에이스", null).size());
        assertEquals(0, service.getLoans("requested, HOLD,", null, 901L).size());

        verify(loanRepository, times(3)).search(EnumSet.of(LoanStatus.REQUESTED, LoanStatus.HOLD));
    }

    @Test
    void invalidStatusThrowsBadRequest() {
        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getLoans("REQUESTED,DONE", null, null));

        assertEquals(LoanErrorCode.INVALID_LOAN_STATUS, exception.getErrorCode());
        verify(loanRepository, never()).search(any());
    }

    @Test
    void detailWritesViewLogAndReturnsLoanWithLatestGrade() {
        Loan loan = loan(14L, LoanStatus.REQUESTED);
        Employee employee = employee(7L, "이도윤");
        when(loanRepository.findDetailById(14L)).thenReturn(Optional.of(loan));
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee));
        stubDetailLookups();
        when(gradeRepository.findLatestByCompanyIds(List.of(902L))).thenReturn(List.of(Grade.builder()
                .company(supplier)
                .gradeStatus(GradeStatus.WATCH)
                .defaultProbability(new BigDecimal("0.053"))
                .calculatedAt(LocalDateTime.of(2026, 11, 1, 9, 0))
                .triggerType(GradeTriggerType.MONTHLY)
                .build()));

        LoanDetailResponse response = service.getLoan(14L, 7L, " 승인 심사 ");

        assertEquals(14L, response.loanId());
        assertEquals("청운테크(주)", response.companyName());
        assertEquals(LoanReviewStatus.PENDING, response.reviewStatus());
        assertNull(response.employeeName());
        assertEquals("020", response.account().bankCode());
        assertEquals("1005-402-551200", response.account().accountCode());
        assertEquals("PO-1002", response.order().orderNumber());
        assertEquals(new BigDecimal("400000000"), response.order().orderAmount());
        assertEquals(LocalDate.of(2027, 1, 5), response.order().deliveryDueDate());
        assertEquals(new BigDecimal("500000000"), response.creditLimit().approvedAmount());
        assertEquals(GradeStatus.WATCH, response.gradeStatus());

        ArgumentCaptor<Log> logCaptor = ArgumentCaptor.forClass(Log.class);
        verify(logRepository).save(logCaptor.capture());
        Log log = logCaptor.getValue();
        assertEquals(LogActionType.VIEW_EVALUATION, log.getActionType());
        assertEquals(LogOutcome.SUCCESS, log.getOutcome());
        assertEquals("승인 심사", log.getReason());
        assertEquals(14L, log.getTargetId());
        assertEquals(supplier, log.getCompany());
        assertEquals(employee, log.getEmployee());
    }

    @Test
    void detailWithoutGradeReturnsNullGrade() {
        Loan loan = loan(14L, LoanStatus.EXECUTED);
        when(loanRepository.findDetailById(14L)).thenReturn(Optional.of(loan));
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee(7L, "이도윤")));
        stubDetailLookups();
        when(gradeRepository.findLatestByCompanyIds(List.of(902L))).thenReturn(List.of());

        assertNull(service.getLoan(14L, 7L, "사후관리").gradeStatus());
    }

    @Test
    void invalidOrMissingReasonThrowsBadRequest() {
        GeneralException wrong = assertThrows(GeneralException.class, () -> service.getLoan(14L, 7L, "그냥"));
        GeneralException missing = assertThrows(GeneralException.class, () -> service.getLoan(14L, 7L, null));

        assertEquals(LoanErrorCode.INVALID_VIEW_REASON, wrong.getErrorCode());
        assertEquals(LoanErrorCode.INVALID_VIEW_REASON, missing.getErrorCode());
        verify(loanRepository, never()).findDetailById(anyLong());
        verify(logRepository, never()).save(any());
    }

    @Test
    void unknownLoanThrowsNotFoundWithoutLog() {
        when(loanRepository.findDetailById(99L)).thenReturn(Optional.empty());

        GeneralException exception = assertThrows(GeneralException.class,
                () -> service.getLoan(99L, 7L, "고객 문의 대응"));

        assertEquals(LoanErrorCode.LOAN_NOT_FOUND, exception.getErrorCode());
        verify(logRepository, never()).save(any());
    }

    private void stubListLookups() {
        when(orderRepository.findAllById(Set.of(1002L))).thenReturn(List.of(order));
        when(companyRepository.findAllById(Set.of(901L, 902L))).thenReturn(List.of(buyer, supplier));
    }

    private void stubDetailLookups() {
        when(orderRepository.findById(1002L)).thenReturn(Optional.of(order));
        when(companyRepository.findById(902L)).thenReturn(Optional.of(supplier));
    }

    private Loan loan(Long id, LoanStatus status) {
        order = Order.builder()
                .orderNumber("PO-1002")
                .buyer(buyer)
                .supplier(supplier)
                .itemName("브래킷 도금")
                .orderAmount(new BigDecimal("400000000"))
                .deliveryDueDate(LocalDate.of(2027, 1, 5))
                .orderStatus("DELIVERED")
                .build();
        ReflectionTestUtils.setField(order, "id", 1002L);
        Account account = Account.builder().bankCode("020").accountCode("1005-402-551200").company(supplier).build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        ReflectionTestUtils.setField(creditInfo, "id", 31L);
        LimitApplication application = LimitApplication.builder()
                .supplierCompany(supplier)
                .buyerCompany(buyer)
                .account(account)
                .creditInfo(creditInfo)
                .build();
        CreditLimit creditLimit = CreditLimit.builder()
                .limitApplication(application)
                .approvedAmount(new BigDecimal("500000000"))
                .usedAmount(BigDecimal.ZERO)
                .build();
        ReflectionTestUtils.setField(creditLimit, "id", 9L);
        Loan loan = Loan.builder()
                .loanAmount(new BigDecimal("320000000"))
                .order(order)
                .creditLimit(creditLimit)
                .status(status)
                .reviewStatus(LoanReviewStatus.PENDING)
                .build();
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private Employee employee(Long id, String name) {
        Employee employee = Employee.builder().name(name).build();
        ReflectionTestUtils.setField(employee, "id", id);
        return employee;
    }
}
