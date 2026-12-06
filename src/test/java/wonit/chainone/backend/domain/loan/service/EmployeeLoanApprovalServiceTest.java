package wonit.chainone.backend.domain.loan.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.dto.response.LoanApprovalResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.LoanApprovalErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeLoanApprovalServiceTest {
    @Mock LoanRepository loans;
    @Mock LogRepository logs;
    @Mock EmployeeRepository employees;
    @Mock OrderRepository orders;
    @Mock CompanyRepository companies;
    @Mock wonit.chainone.backend.domain.loan.repository.EmployeeLoanQueryRepository loanQuery;

    EmployeeLoanApprovalService service;
    Employee reviewer;
    Company supplier;
    Company buyer;
    LimitApplication application;

    @BeforeEach
    void setUp() {
        service = new EmployeeLoanApprovalService(loans, logs, employees, orders, companies, loanQuery);
        reviewer = Employee.builder().employeeNumber("E7").name("이도윤").role(EmployeeRole.REVIEWER).build();
        ReflectionTestUtils.setField(reviewer, "id", 7L);
        supplier = company(3L, "청운테크(주)");
        buyer = company(8L, "대한오토(주)");
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        ReflectionTestUtils.setField(creditInfo, "id", 1L);
        application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer).account(account)
                .creditInfo(creditInfo)
                .status(LimitApplicationStatus.APPROVED).build();
    }

    @Test
    void approveExecutesLoanReservesLimitAndWritesLog() {
        LocalDate dueDate = LocalDate.of(2027, 1, 5);
        CreditLimit limit = limit("2200000000", "1360000000", LocalDate.now().plusYears(1));
        Loan loan = loan(14L, LoanStatus.HOLD, "540000000", limit, dueDate);
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(loans.findForApproval(14L)).thenReturn(Optional.of(loan));

        LoanApprovalResponse result = service.approve(14L, employeeJwt());

        assertEquals(new LoanApprovalResponse(14L, LoanStatus.EXECUTED, LoanReviewStatus.APPROVED,
                LocalDate.now(), LocalDate.of(2027, 3, 6), "이도윤"), result);
        assertEquals(reviewer, loan.getEmployee());
        assertEquals(0, new BigDecimal("1900000000").compareTo(limit.getUsedAmount()));
        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).save(log.capture());
        assertEquals(LogActionType.APPROVE, log.getValue().getActionType());
        assertEquals(LogOutcome.SUCCESS, log.getValue().getOutcome());
        assertEquals(14L, log.getValue().getTargetId());
        assertEquals(supplier, log.getValue().getCompany());
        assertEquals(reviewer, log.getValue().getEmployee());
    }

    @Test
    void approveRejectsMissingOrAlreadyProcessedLoan() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        when(loans.findForApproval(1L)).thenReturn(Optional.empty());
        assertError(LoanApprovalErrorCode.LOAN_NOT_FOUND, () -> service.approve(1L, employeeJwt()));

        CreditLimit limit = limit("2200000000", "0", LocalDate.now().plusYears(1));
        Loan processed = loan(14L, LoanStatus.EXECUTED, "100", limit, LocalDate.of(2027, 1, 5));
        when(loans.findForApproval(14L)).thenReturn(Optional.of(processed));
        assertError(LoanApprovalErrorCode.LOAN_NOT_PENDING, () -> service.approve(14L, employeeJwt()));
        verify(logs, never()).save(any());
    }

    @Test
    void approveRejectsInsufficientOrExpiredLimitWithoutChangingIt() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        CreditLimit tight = limit("1000000000", "900000000", LocalDate.now().plusYears(1));
        Loan big = loan(14L, LoanStatus.REQUESTED, "200000000", tight, LocalDate.of(2027, 1, 5));
        when(loans.findForApproval(14L)).thenReturn(Optional.of(big));
        assertError(LoanApprovalErrorCode.CREDIT_LIMIT_INSUFFICIENT, () -> service.approve(14L, employeeJwt()));
        assertEquals(0, new BigDecimal("900000000").compareTo(tight.getUsedAmount()));
        assertEquals(LoanStatus.REQUESTED, big.getStatus());

        CreditLimit expired = limit("1000000000", "0", LocalDate.now().minusDays(1));
        Loan expiredLoan = loan(15L, LoanStatus.REQUESTED, "100", expired, LocalDate.of(2027, 1, 5));
        when(loans.findForApproval(15L)).thenReturn(Optional.of(expiredLoan));
        assertError(LoanApprovalErrorCode.CREDIT_LIMIT_EXPIRED, () -> service.approve(15L, employeeJwt()));
    }

    @Test
    void approveRejectsOrderWithoutDueDate() {
        when(employees.findById(7L)).thenReturn(Optional.of(reviewer));
        CreditLimit limit = limit("1000000000", "0", LocalDate.now().plusYears(1));
        Loan loan = loan(14L, LoanStatus.REQUESTED, "100", limit, null);
        when(loans.findForApproval(14L)).thenReturn(Optional.of(loan));

        assertError(LoanApprovalErrorCode.DELIVERY_DUE_DATE_MISSING, () -> service.approve(14L, employeeJwt()));
        assertEquals(0, BigDecimal.ZERO.compareTo(limit.getUsedAmount()));
    }

    @Test
    void companyTokenIsDenied() {
        Jwt companyJwt = Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("COMPANY:3").claim("accountType", "COMPANY").build();

        assertError(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED, () -> service.approve(14L, companyJwt));
        verifyNoInteractions(loans, logs);
    }

    private Loan loan(Long id, LoanStatus status, String amount, CreditLimit limit, LocalDate dueDate) {
        Order order = Order.builder().orderNumber("PO-1").buyer(buyer).supplier(supplier).itemName("도어 트림")
                .orderAmount(new BigDecimal("700000000")).deliveryDueDate(dueDate).orderStatus("ACCEPTED").build();
        ReflectionTestUtils.setField(order, "id", id);
        lenient().when(orders.findById(id)).thenReturn(Optional.of(order));
        lenient().when(companies.findById(supplier.getId())).thenReturn(Optional.of(supplier));
        Loan loan = Loan.builder().loanAmount(new BigDecimal(amount)).order(order).creditLimit(limit)
                .status(status).reviewStatus(LoanReviewStatus.PENDING).build();
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }

    private CreditLimit limit(String approved, String used, LocalDate endDate) {
        return CreditLimit.builder().limitApplication(application).approvedAmount(new BigDecimal(approved))
                .usedAmount(new BigDecimal(used)).startDate(LocalDate.now().minusYears(1)).endDate(endDate).build();
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private Jwt employeeJwt() {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("EMPLOYEE:7").claim("accountType", "EMPLOYEE").build();
    }

    private void assertError(Object code, Executable executable) {
        GeneralException error = assertThrows(GeneralException.class, executable);
        assertEquals(code, error.getErrorCode());
    }
}
