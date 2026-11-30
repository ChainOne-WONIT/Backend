package wonit.chainone.backend.domain.employee.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "employee", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"employee_no"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Employee extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "employee_no", nullable = false)
    private String employeeNumber;

    @Column(name = "password")
    private String password;

    @Column(name = "name")
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private EmployeeRole role;

    @Builder
    public Employee(
            String employeeNumber,
            String password,
            String name,
            EmployeeRole role
    ) {
        this.employeeNumber = employeeNumber;
        this.password = password;
        this.name = name;
        this.role = role;
    }
}

