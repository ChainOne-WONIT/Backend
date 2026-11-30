package wonit.chainone.backend.domain.employee.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    Optional<Employee> findByEmployeeNumber(String employeeNumber);
}
