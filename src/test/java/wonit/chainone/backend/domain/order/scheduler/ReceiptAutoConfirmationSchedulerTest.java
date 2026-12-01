package wonit.chainone.backend.domain.order.scheduler;

import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import wonit.chainone.backend.domain.order.repository.DeliveryRepository;
import wonit.chainone.backend.domain.order.service.OrderDeliveryService;

class ReceiptAutoConfirmationSchedulerTest {
    @Test
    void continuesWithNextOrderAndPageAfterOneFailure() {
        var repository = mock(DeliveryRepository.class);
        var service = mock(OrderDeliveryService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        var cutoff = LocalDateTime.now(clock).minusDays(10);
        var page = PageRequest.of(0, 100);
        when(repository.findUnconfirmedOrderIds(cutoff, 0, page)).thenReturn(List.of(1L, 2L));
        when(repository.findUnconfirmedOrderIds(cutoff, 2, page)).thenReturn(List.of(3L));
        when(repository.findUnconfirmedOrderIds(cutoff, 3, page)).thenReturn(List.of());
        when(service.autoConfirmReceipt(1L)).thenThrow(new IllegalStateException("one failed order"));

        new ReceiptAutoConfirmationScheduler(repository, service, clock).confirmOverdueReceipts();

        verify(service).autoConfirmReceipt(1L);
        verify(service).autoConfirmReceipt(2L);
        verify(service).autoConfirmReceipt(3L);
        verify(repository).findUnconfirmedOrderIds(cutoff, 3, page);
    }

    @Test
    void emptyBatchDoesNotModifyOrders() {
        var repository = mock(DeliveryRepository.class);
        var service = mock(OrderDeliveryService.class);
        Clock clock = Clock.systemUTC();
        new ReceiptAutoConfirmationScheduler(repository, service, clock).confirmOverdueReceipts();
        verifyNoInteractions(service);
    }
}
