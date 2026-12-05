package wonit.chainone.backend.domain.loan.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.order.entity.Order;

/** 대출 목록 한 줄. 신청 기업은 근거 발주의 수주 기업, 발주처는 발주한 기업입니다. */
public record LoanSummaryResponse(
        Long loanId,
        String companyName,
        Long orderId,
        String orderNumber,
        String itemName,
        String buyerCompanyName,
        BigDecimal loanAmount,
        LoanStatus status,
        LocalDateTime createdAt,
        LocalDate loanExecutionDate,
        LocalDate loanExpirationDate
) {
    public static LoanSummaryResponse from(Loan loan) {
        Order order = loan.getOrder();
        return new LoanSummaryResponse(
                loan.getId(),
                order.getSupplier().getCompanyName(),
                order.getId(),
                order.getOrderNumber(),
                order.getItemName(),
                order.getBuyer().getCompanyName(),
                loan.getLoanAmount(),
                loan.getStatus(),
                loan.getCreatedAt(),
                loan.getLoanExecutionDate(),
                loan.getLoanExpirationDate()
        );
    }
}
