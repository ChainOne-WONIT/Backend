package wonit.chainone.backend.domain.company.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "company_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompanyEvent extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    private CompanyEventType eventType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "occurred_on", nullable = false)
    private LocalDate occurredOn;

    // 등급 변화 등 메모 (예: BB → BB-)
    @Column(name = "detail")
    private String detail;

    // 취소된 이벤트는 목록에 남기되 흐리게 표시한다
    @Column(name = "cancelled", nullable = false)
    private boolean cancelled;

    @Builder
    public CompanyEvent(
            CompanyEventType eventType,
            Company company,
            Employee employee,
            LocalDate occurredOn,
            String detail
    ) {
        this.eventType = eventType;
        this.company = company;
        this.employee = employee;
        this.occurredOn = occurredOn;
        this.detail = detail;
        this.cancelled = false;
    }
}
