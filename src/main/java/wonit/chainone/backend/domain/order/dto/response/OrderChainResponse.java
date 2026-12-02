package wonit.chainone.backend.domain.order.dto.response;

import java.math.BigDecimal;
import java.util.List;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public record OrderChainResponse(
        Long rootOrderId,
        Long leafOrderId,
        String rootCompanyName,
        BigDecimal orderTotal,
        BigDecimal loanBalance,
        List<Node> nodes,
        List<ChainOrder> orders
) {
    public record Node(
            Long companyId,
            String companyName,
            String tier,
            String alertStage
    ) {
    }

    public record ChainOrder(
            Long orderId,
            String orderNumber,
            String buyerCompanyName,
            String supplierCompanyName,
            BigDecimal orderAmount,
            String orderStatus,
            ChainLoan loan
    ) {
    }

    public record ChainLoan(
            Long loanId,
            BigDecimal loanAmount,
            LoanStatus status
    ) {
    }
}
