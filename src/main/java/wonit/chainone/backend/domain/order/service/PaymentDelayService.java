package wonit.chainone.backend.domain.order.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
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
        List<OrderPayment> payments;
        if (keyword == null) {
            payments = paymentRepository.search(receiptStatus);
        } else {
            // 회사는 RDS에 있으므로 검색어에 맞는 회사 id를 먼저 구해 trade 조회 대상을 좁힌다
            List<Long> companyIds = companyRepository.findIdsByCompanyNameContaining(keyword);
            if (companyIds.isEmpty()) {
                return List.of();
            }
            payments = paymentRepository.searchByParties(receiptStatus, companyIds);
        }
        if (payments.isEmpty()) {
            return List.of();
        }
        Set<Long> partyIds = new HashSet<>();
        payments.forEach(payment -> {
            partyIds.add(payment.getOrder().getBuyerId());
            partyIds.add(payment.getOrder().getSupplierId());
        });
        Map<Long, String> names = companyRepository.findAllById(partyIds).stream()
                .collect(Collectors.toMap(Company::getId, Company::getCompanyName));
        LocalDate today = LocalDate.now();
        return payments.stream()
                .map(payment -> response(payment, names, today))
                .toList();
    }

    private PaymentDelayResponse response(OrderPayment payment, Map<Long, String> names, LocalDate today) {
        Order order = payment.getOrder();
        return new PaymentDelayResponse(payment.getId(), order.getId(), order.getOrderNumber(), order.getItemName(),
                order.getBuyerId(), names.getOrDefault(order.getBuyerId(), ""),
                order.getSupplierId(), names.getOrDefault(order.getSupplierId(), ""),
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
