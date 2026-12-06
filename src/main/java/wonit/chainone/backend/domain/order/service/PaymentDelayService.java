package wonit.chainone.backend.domain.order.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.dto.response.PaymentDelayResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.repository.OrderPaymentQueryRepository;

@Service
@Transactional(readOnly = true, transactionManager = "tradeTransactionManager")
@RequiredArgsConstructor
public class PaymentDelayService {
    private final OrderPaymentQueryRepository paymentRepository;
    private final CompanyRepository companyRepository;
    private final EmployeeResolver employeeResolver;

    public List<PaymentDelayResponse> payments(ReceiptStatus receiptStatus, String companyName, Jwt jwt) {
        employeeResolver.require(jwt);
        String keyword = companyName == null || companyName.isBlank() ? null : companyName.trim();
        LocalDate today = LocalDate.now();
        return paymentRepository.search(receiptStatus).stream()
                .filter(payment -> keyword == null || partyName(payment.getOrder().getBuyerId())
                        .toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))
                        || partyName(payment.getOrder().getSupplierId())
                        .toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)))
                .map(payment -> response(payment, today))
                .toList();
    }

    private PaymentDelayResponse response(OrderPayment payment, LocalDate today) {
        Order order = payment.getOrder();
        return new PaymentDelayResponse(payment.getId(), order.getId(), order.getOrderNumber(), order.getItemName(),
                order.getBuyerId(), partyName(order.getBuyerId()),
                order.getSupplierId(), partyName(order.getSupplierId()),
                payment.getPaymentAmount(), order.getExpectedPaymentDate(),
                delayDays(order.getExpectedPaymentDate(), today), payment.getReceiptStatus());
    }

    private String partyName(Long companyId) {
        return companyRepository.findById(companyId).map(Company::getCompanyName).orElse("");
    }

    // 지연 일수 = 오늘 − 지급 예정일 (예정일 전이면 0, 예정일이 없으면 null)
    static Long delayDays(LocalDate expectedPaymentDate, LocalDate today) {
        if (expectedPaymentDate == null) {
            return null;
        }
        return Math.max(0, ChronoUnit.DAYS.between(expectedPaymentDate, today));
    }
}
