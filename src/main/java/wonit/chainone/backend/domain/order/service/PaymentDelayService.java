package wonit.chainone.backend.domain.order.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.order.dto.response.PaymentDelayResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.repository.OrderPaymentQueryRepository;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PaymentDelayService {
    private final OrderPaymentQueryRepository paymentRepository;
    private final EmployeeResolver employeeResolver;

    public List<PaymentDelayResponse> payments(ReceiptStatus receiptStatus, String companyName, Jwt jwt) {
        employeeResolver.require(jwt);
        String keyword = companyName == null || companyName.isBlank() ? null : companyName.trim();
        LocalDate today = LocalDate.now();
        return paymentRepository.search(receiptStatus, keyword).stream()
                .map(payment -> response(payment, today))
                .toList();
    }

    private PaymentDelayResponse response(OrderPayment payment, LocalDate today) {
        Order order = payment.getOrder();
        return new PaymentDelayResponse(payment.getId(), order.getId(), order.getOrderNumber(), order.getItemName(),
                order.getBuyer().getId(), order.getBuyer().getCompanyName(),
                order.getSupplier().getId(), order.getSupplier().getCompanyName(),
                payment.getPaymentAmount(), order.getExpectedPaymentDate(),
                delayDays(order.getExpectedPaymentDate(), today), payment.getReceiptStatus());
    }

    // 지연 일수 = 오늘 − 지급 예정일 (예정일 전이면 0, 예정일이 없으면 null)
    static Long delayDays(LocalDate expectedPaymentDate, LocalDate today) {
        if (expectedPaymentDate == null) {
            return null;
        }
        return Math.max(0, ChronoUnit.DAYS.between(expectedPaymentDate, today));
    }
}
