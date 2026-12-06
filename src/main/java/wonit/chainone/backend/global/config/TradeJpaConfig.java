package wonit.chainone.backend.global.config;

import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.transaction.PlatformTransactionManager;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;

@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackageClasses = {CreditInfoRepository.class, OrderRepository.class},
        entityManagerFactoryRef = "tradeEntityManagerFactory",
        transactionManagerRef = "tradeTransactionManager")
public class TradeJpaConfig {
    @Bean(name = "tradeEntityManagerFactory")
    LocalContainerEntityManagerFactoryBean tradeEntityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("tradeDataSource") DataSource dataSource,
            @Value("${spring.jpa.hibernate.ddl-auto:none}") String ddlAuto) {
        return builder.dataSource(dataSource)
                .managedTypes(PersistenceManagedTypes.of(CreditInfo.class.getName(), Order.class.getName(),
                        Delivery.class.getName(), OrderPayment.class.getName()))
                .persistenceUnit("trade")
                .properties(Map.of("hibernate.hbm2ddl.auto", ddlAuto))
                .build();
    }

    @Bean(name = "tradeTransactionManager")
    PlatformTransactionManager tradeTransactionManager(
            @Qualifier("tradeEntityManagerFactory") EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
