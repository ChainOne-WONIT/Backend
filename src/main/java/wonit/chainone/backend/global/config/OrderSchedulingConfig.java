package wonit.chainone.backend.global.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class OrderSchedulingConfig {
    @Bean
    public Clock orderClock() {
        return Clock.systemDefaultZone();
    }
}
