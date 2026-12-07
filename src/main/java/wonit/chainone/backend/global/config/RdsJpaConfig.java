package wonit.chainone.backend.global.config;

import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.transaction.PlatformTransactionManager;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CompanyEvent;
import wonit.chainone.backend.domain.account.repository.AccountRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.entity.LoanRepayment;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.TermRepository;

@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackageClasses = {CompanyRepository.class, LimitApplicationRepository.class,
                EmployeeRepository.class, LoanRepository.class, LogRepository.class, TermRepository.class,
                AccountRepository.class},
        entityManagerFactoryRef = "rdsEntityManagerFactory",
        transactionManagerRef = "rdsTransactionManager")
public class RdsJpaConfig {
    @Bean(name = "rdsEntityManagerFactory")
    @Primary
    LocalContainerEntityManagerFactoryBean rdsEntityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("rdsDataSource") DataSource dataSource,
            @Value("${spring.jpa.hibernate.ddl-auto:none}") String ddlAuto) {
        return builder.dataSource(dataSource)
                .managedTypes(PersistenceManagedTypes.of(
                        Account.class.getName(), Alert.class.getName(), Company.class.getName(),
                        CompanyEvent.class.getName(), ApplicationConsent.class.getName(),
                        CreditLimit.class.getName(), Grade.class.getName(), LimitApplication.class.getName(),
                        Employee.class.getName(), Loan.class.getName(), LoanRepayment.class.getName(),
                        Log.class.getName(), CompanyTerm.class.getName(), Term.class.getName()))
                .persistenceUnit("rds")
                .properties(Map.of("hibernate.hbm2ddl.auto", ddlAuto))
                .build();
    }

    @Bean(name = "rdsTransactionManager")
    @Primary
    PlatformTransactionManager rdsTransactionManager(
            @Qualifier("rdsEntityManagerFactory") EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
