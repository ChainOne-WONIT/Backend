package wonit.chainone.backend.domain.loan.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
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
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.loan.dto.response.LoanRejectResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.LoanRejectErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeLoanRejectServiceTest {
    @Mock LoanRepository loans;
    @Mock LogRepository logs;
    @Mock EmployeeResolver employeeResolver;
    @Mock OrderRepository orders;
    @Mock CompanyRepository companies;

    EmployeeLoanRejectService service;
    Employee reviewer;
    Company supplier;
    Company buyer;
    Jwt jwt;

    @BeforeEach
    void setUp() {
        service = new EmployeeLoanRejectService(loans, logs, employeeResolver, orders, companies);
        reviewer = Employee.builder().employeeNumber("E7").name("이도윤").role(EmployeeRole.REVIEWER).build();
        supplier = Company.builder().companyName("청운테크(주)").build();
        buyer = Company.builder().companyName("대한오토(주)").build();
        ReflectionTestUtils.setField(supplier, "id", 3L);
        ReflectionTestUtils.setField(buyer, "id", 8L);
        jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7").build();
        when(employeeResolver.require(jwt)).thenReturn(reviewer);
    }

    @Test
    void rejectStoresReasonKeepsLimitAndWritesLog() {
        Loan loan = loan(LoanReviewStatus.PENDING);
        when(loans.findForReview(14L)).thenReturn(Optional.of(loan));

        LoanRejectResponse result = service.reject(14L, " 근거 발주의 거래 실재성 확인 불가 ", jwt);

        assertEquals(new LoanRejectResponse(14L, LoanReviewStatus.REJECTED, "근거 발주의 거래 실재성 확인 불가"), result);
        assertEquals(LoanStatus.REQUESTED, loan.getStatus());
        assertEquals(reviewer, loan.getEmployee());
        assertEquals(0, new BigDecimal("300000000").compareTo(loan.getCreditLimit().getUsedAmount()));
        ArgumentCaptor<Log> log = ArgumentCaptor.forClass(Log.class);
        verify(logs).save(log.capture());
        assertEquals(LogActionType.REJECT, log.getValue().getActionType());
        assertEquals(14L, log.getValue().getTargetId());
        assertEquals("근거 발주의 거래 실재성 확인 불가", log.getValue().getReason());
        assertEquals(supplier, log.getValue().getCompany());
    }

    @Test
    void rejectRequiresPendingReview() {
        when(loans.findForReview(1L)).thenReturn(Optional.empty());
        assertEquals(LoanRejectErrorCode.LOAN_NOT_FOUND,
                assertThrows(GeneralException.class, () -> service.reject(1L, "사유", jwt)).getErrorCode());

        Loan processed = loan(LoanReviewStatus.APPROVED);
        when(loans.findForReview(14L)).thenReturn(Optional.of(processed));
        assertEquals(LoanRejectErrorCode.LOAN_NOT_UNDER_REVIEW,
                assertThrows(GeneralException.class, () -> service.reject(14L, "사유", jwt)).getErrorCode());
        verify(logs, never()).save(any());
    }

    private Loan loan(LoanReviewStatus reviewStatus) {
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("1").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        ReflectionTestUtils.setField(creditInfo, "id", 1L);
        LimitApplication application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                .account(account).creditInfo(creditInfo)
                .status(LimitApplicationStatus.APPROVED).build();
        CreditLimit limit = CreditLimit.builder().limitApplication(application)
                .approvedAmount(new BigDecimal("1000000000")).usedAmount(new BigDecimal("300000000"))
                .startDate(LocalDate.now().minusDays(1)).endDate(LocalDate.now().plusYears(1)).build();
        Order order = Order.builder().orderNumber("PO-1").buyer(buyer).supplier(supplier).itemName("도어 트림")
                .orderAmount(new BigDecimal("500000000")).build();
        ReflectionTestUtils.setField(order, "id", 1L);
        lenient().when(orders.findById(1L)).thenReturn(Optional.of(order));
        lenient().when(companies.findById(3L)).thenReturn(Optional.of(supplier));
        Loan loan = Loan.builder().loanAmount(new BigDecimal("400000000")).order(order).creditLimit(limit)
                .status(LoanStatus.REQUESTED).reviewStatus(reviewStatus).build();
        ReflectionTestUtils.setField(loan, "id", 14L);
        return loan;
    }
}
