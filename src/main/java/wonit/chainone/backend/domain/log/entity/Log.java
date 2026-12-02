package wonit.chainone.backend.domain.log.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.enums.LogTargetType;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "log")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Log extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "action_type", nullable = false)
    private LogActionType actionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false)
    private LogOutcome outcome;

    @Column(name = "reason")
    private String reason;

    @Column(name = "target_id")
    private Long targetId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "target_type", length = 50)
    private LogTargetType targetType;

    @Column(name = "request_id")
    private String requestId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @Builder
    public Log(
            LogActionType actionType,
            LogOutcome outcome,
            String reason,
            Long targetId,
            LogTargetType targetType,
            String requestId,
            Company company,
            Employee employee
    ) {
        this.actionType = actionType;
        this.outcome = outcome;
        this.reason = reason;
        this.targetId = targetId;
        this.targetType = targetType;
        this.requestId = requestId;
        this.company = company;
        this.employee = employee;
    }
}

