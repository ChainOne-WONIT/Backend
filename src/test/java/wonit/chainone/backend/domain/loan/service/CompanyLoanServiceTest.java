package wonit.chainone.backend.domain.loan.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.loan.dto.response.CompanyLoanResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanApplyResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.CompanyLoanErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderFundRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@ExtendWith(MockitoExtension.class)
class CompanyLoanServiceTest {
    @Mock OrderFundRepository orders;
    @Mock CreditLimitRepository limits;
    @Mock LoanRepository loans;
    @Mock LoanRepaymentRepository repayments;

    CompanyLoanService service;
    Company supplier;
    Company buyer;
    LimitApplication application;

    @BeforeEach
    void setUp() {
        service = new CompanyLoanService(orders, limits, loans, repayments);
        supplier = company(3L, "동진산업(주)");
        buyer = company(7L, "대한오토(주)");
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                .account(account).creditInfo(creditInfo).status(LimitApplicationStatus.APPROVED).build();
    }

    @Test
    void applyRequestsEightyPercentOfOrderAmount() {
        Order order = order(2047L, "680000000", LocalDateTime.of(2026, 11, 20, 9, 0));
        CreditLimit limit = limit(22L, "2200000000", "1000000000", LocalDate.now().plusYears(1));
        when(orders.findWithPartiesById(2047L)).thenReturn(Optional.of(order));
        when(limits.findLatestForUpdate(eq(3L), eq(7L), any(Pageable.class))).thenReturn(List.of(limit));
        when(loans.existsActiveByOrderId(2047L)).thenReturn(false);
        when(loans.sumPendingAmountByCreditLimit(22L)).thenReturn(new BigDecimal("100000000"));
        when(loans.saveAndFlush(any(Loan.class))).thenAnswer(invocation -> {
            Loan loan = invocation.getArgument(0);
            ReflectionTestUtils.setField(loan, "id", 16L);
            return loan;
        });

        LoanApplyResponse result = service.apply(3L, 2047L);

        assertEquals(16L, result.loanId());
        assertEquals(2047L, result.orderId());
        assertEquals(0, new BigDecimal("544000000").compareTo(result.loanAmount()));
        assertEquals(LoanStatus.REQUESTED, result.status());
        ArgumentCaptor<Loan> saved = ArgumentCaptor.forClass(Loan.class);
        verify(loans).saveAndFlush(saved.capture());
        assertEquals(LoanReviewStatus.PENDING, saved.getValue().getReviewStatus());
        assertEquals(limit, saved.getValue().getCreditLimit());
    }

    @Test
    void applyIsCappedByRemainingLimitIncludingPendingLoans() {
        Order order = order(2047L, "680000000", LocalDateTime.of(2026, 11, 20, 9, 0));
        CreditLimit limit = limit(22L, "1000000000", "500000000", LocalDate.now().plusYears(1));
        when(orders.findWithPartiesById(2047L)).thenReturn(Optional.of(order));
        when(limits.findLatestForUpdate(eq(3L), eq(7L), any(Pageable.class))).thenReturn(List.of(limit));
        when(loans.sumPendingAmountByCreditLimit(22L)).thenReturn(new BigDecimal("200000000"));
        when(loans.saveAndFlush(any(Loan.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LoanApplyResponse result = service.apply(3L, 2047L);

        assertEquals(0, new BigDecimal("300000000").compareTo(result.loanAmount()));
    }

    @Test
    void applyRejectsWhenLimitIsUsedUp() {
        Order order = order(2047L, "680000000", LocalDateTime.of(2026, 11, 20, 9, 0));
        CreditLimit limit = limit(22L, "1000000000", "800000000", LocalDate.now().plusYears(1));
        when(orders.findWithPartiesById(2047L)).thenReturn(Optional.of(order));
        when(limits.findLatestForUpdate(eq(3L), eq(7L), any(Pageable.class))).thenReturn(List.of(limit));
        when(loans.sumPendingAmountByCreditLimit(22L)).thenReturn(new BigDecimal("200000000"));

        assertError(CompanyLoanErrorCode.CREDIT_LIMIT_INSUFFICIENT, () -> service.apply(3L, 2047L));
        verify(loans, never()).saveAndFlush(any());
    }

    @Test
    void applyRejectsMissingOrderAndBuyerSide() {
        when(orders.findWithPartiesById(1L)).thenReturn(Optional.empty());
        assertError(CompanyLoanErrorCode.ORDER_NOT_FOUND, () -> service.apply(3L, 1L));

        Order order = order(2047L, "680000000", LocalDateTime.of(2026, 11, 20, 9, 0));
        when(orders.findWithPartiesById(2047L)).thenReturn(Optional.of(order));
        assertError(AuthErrorCode.ACCESS_DENIED, () -> service.apply(7L, 2047L));
    }

    @Test
    void applyRejectsOrderNotAcceptedOrAlreadyPaid() {
        when(orders.findWithPartiesById(1L)).thenReturn(Optional.of(order(1L, "100", null)));
        assertError(CompanyLoanErrorCode.ORDER_NOT_ACCEPTED, () -> service.apply(3L, 1L));

        Order paid = order(2L, "100", LocalDateTime.of(2026, 11, 1, 9, 0));
        ReflectionTestUtils.setField(paid, "fullyPaidAt", LocalDateTime.of(2026, 11, 28, 9, 0));
        when(orders.findWithPartiesById(2L)).thenReturn(Optional.of(paid));
        assertError(CompanyLoanErrorCode.ORDER_ALREADY_PAID, () -> service.apply(3L, 2L));
    }

    @Test
    void applyRejectsMissingLimitExistingLoanAndExpiredLimit() {
        Order order = order(2047L, "680000000", LocalDateTime.of(2026, 11, 20, 9, 0));
        when(orders.findWithPartiesById(2047L)).thenReturn(Optional.of(order));
        when(limits.findLatestForUpdate(eq(3L), eq(7L), any(Pageable.class))).thenReturn(List.of());
        assertError(CompanyLoanErrorCode.CREDIT_LIMIT_NOT_FOUND, () -> service.apply(3L, 2047L));

        CreditLimit expired = limit(22L, "2200000000", "0", LocalDate.now().minusDays(1));
        when(limits.findLatestForUpdate(eq(3L), eq(7L), any(Pageable.class))).thenReturn(List.of(expired));
        when(loans.existsActiveByOrderId(2047L)).thenReturn(true);
        assertError(CompanyLoanErrorCode.LOAN_ALREADY_EXISTS, () -> service.apply(3L, 2047L));

        when(loans.existsActiveByOrderId(2047L)).thenReturn(false);
        assertError(CompanyLoanErrorCode.CREDIT_LIMIT_EXPIRED, () -> service.apply(3L, 2047L));
    }

    @Test
    void myLoansShowsRepaidAtOnlyForRepaidLoans() {
        CreditLimit limit = limit(22L, "2200000000", "0", LocalDate.now().plusYears(1));
        Order first = order(2026L, "750000000", LocalDateTime.of(2026, 11, 1, 9, 0));
        ReflectionTestUtils.setField(first, "orderNumber", "PO-2026");
        Loan executed = loan(12L, first, limit, LoanStatus.EXECUTED);
        Loan repaid = loan(9L, first, limit, LoanStatus.REPAID);
        LocalDateTime repaidAt = LocalDateTime.of(2026, 11, 28, 15, 0);
        when(loans.findCompanyLoans(3L)).thenReturn(List.of(executed, repaid));
        when(repayments.findLastRepaidAt(List.of(9L))).thenReturn(List.<Object[]>of(new Object[]{9L, repaidAt}));

        List<CompanyLoanResponse> result = service.myLoans(3L);

        assertEquals(List.of(12L, 9L), result.stream().map(CompanyLoanResponse::loanId).toList());
        assertEquals("PO-2026", result.getFirst().orderNumber());
        assertEquals("도어 트림 패널", result.getFirst().itemName());
        assertNull(result.getFirst().repaidAt());
        assertEquals(repaidAt, result.get(1).repaidAt());
    }

    private void assertError(Object code, org.junit.jupiter.api.function.Executable executable) {
        GeneralException error = assertThrows(GeneralException.class, executable);
        assertEquals(code, error.getErrorCode());
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private Order order(Long id, String amount, LocalDateTime acceptedAt) {
        Order order = Order.builder().orderNumber("PO-" + id).buyer(buyer).supplier(supplier)
                .itemName("도어 트림 패널").orderAmount(new BigDecimal(amount)).acceptedAt(acceptedAt)
                .orderStatus(acceptedAt == null ? "PENDING" : "ACCEPTED").build();
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }

    private CreditLimit limit(Long id, String approved, String used, LocalDate endDate) {
        CreditLimit limit = CreditLimit.builder().limitApplication(application)
                .approvedAmount(new BigDecimal(approved)).usedAmount(new BigDecimal(used))
                .startDate(LocalDate.now().minusYears(1)).endDate(endDate).build();
        ReflectionTestUtils.setField(limit, "id", id);
        return limit;
    }

    private Loan loan(Long id, Order order, CreditLimit limit, LoanStatus status) {
        Loan loan = Loan.builder().loanAmount(new BigDecimal("600000000")).order(order).creditLimit(limit)
                .status(status).reviewStatus(LoanReviewStatus.APPROVED)
                .loanExecutionDate(LocalDate.of(2026, 11, 6)).loanExpirationDate(LocalDate.of(2027, 2, 16))
                .build();
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }
}
