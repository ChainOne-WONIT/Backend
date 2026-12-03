package wonit.chainone.backend.domain.company.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountResponse;
import wonit.chainone.backend.domain.company.repository.EmployeeCompanyOperationsRepository;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeCompanyAccountService {
    private final EmployeeCompanyOperationsRepository companyRepository;
    private final EmployeeOperationsAccess operationsAccess;

    public List<CompanyAccountResponse> findAccounts(Jwt jwt, String query, boolean lockedOnly) {
        operationsAccess.requireAdmin(jwt);
        String search = query.strip();
        String numberQuery = search.matches("[0-9-]+") ? search.replace("-", "") : "";
        return companyRepository.findCompanyAccounts(search, numberQuery, lockedOnly);
    }
}
