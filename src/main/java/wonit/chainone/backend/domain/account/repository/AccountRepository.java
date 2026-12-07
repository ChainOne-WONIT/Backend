package wonit.chainone.backend.domain.account.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.account.entity.Account;

public interface AccountRepository extends JpaRepository<Account, Long> {
    boolean existsByBankCodeAndAccountCode(String bankCode, String accountCode);
}
