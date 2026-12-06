package wonit.chainone.backend;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/** Keeps legacy single-database repository slices usable after service transaction routing. */
@TestConfiguration(proxyBeanMethods = false)
public class TestTradeTransactionConfig {
    @Bean({"transactionManager", "tradeTransactionManager"})
    PlatformTransactionManager tradeTransactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
