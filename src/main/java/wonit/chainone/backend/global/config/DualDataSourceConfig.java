package wonit.chainone.backend.global.config;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration(proxyBeanMethods = false)
public class DualDataSourceConfig {
    @Bean
    @Primary
    @ConfigurationProperties("app.datasource.rds")
    DataSourceProperties rdsDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "rdsDataSource")
    @Primary
    DataSource rdsDataSource(@Qualifier("rdsDataSourceProperties") DataSourceProperties rdsDataSourceProperties) {
        return rdsDataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    @ConfigurationProperties("app.datasource.trade")
    DataSourceProperties tradeDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "tradeDataSource")
    DataSource tradeDataSource(@Qualifier("tradeDataSourceProperties") DataSourceProperties tradeDataSourceProperties) {
        return tradeDataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }
}
