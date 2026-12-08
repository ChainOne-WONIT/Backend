package wonit.chainone.backend.global.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.global.apiPayload.ApiResponse;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Configuration
public class SecurityConfig {
    @Bean
    SecretKey jwtSecretKey(@Value("${auth.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must contain at least 32 UTF-8 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 모니터링 지표·상태 확인(/actuator/health, info, prometheus)은 토큰 없이 연다.
     * actuator는 관리용 포트(management.server.port)에서만 열리므로, 외부 노출은 그 포트를 막아서 차단한다.
     */
    @Bean
    @Order(0)
    SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher(PathPatternRequestMatcher.withDefaults().matcher("/actuator/**"))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/info", "/actuator/prometheus")
                        .permitAll()
                        .anyRequest().denyAll());
        return http.build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
        jwtConverter.setJwtGrantedAuthoritiesConverter(authorities);
        var orderRegistration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders");
        var orderAcceptance = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/accept");
        var deliveryRegistration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/deliveries");
        var receiptConfirmation = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/deliveries/confirm");
        var paymentRegistration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/payments");
        var paymentConfirmation = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/payments/confirm");
        var paymentNotReceived = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/payments/not-received");
        var orderCancellation = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/cancel");
        var orderRejection = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/reject");
        var employeeOperationsEndpoints = new OrRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/employees/companies/signups"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/employees/companies/{companyId}/signup"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/employees/companies/{companyId}/approve"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/employees/companies/{companyId}/reject"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/employees/companies/locks"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/employees/logs"));
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, error) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            AuthErrorCode authError = AuthErrorCode.TOKEN_INVALID;
            String authorization = request.getHeader("Authorization");
            if (authorization == null || authorization.isBlank()) {
                authError = AuthErrorCode.TOKEN_NOT_EXIST;
            } else {
                for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                    if (cause.getMessage() != null
                            && cause.getMessage().toLowerCase(Locale.ROOT).contains("expired")) {
                        authError = AuthErrorCode.TOKEN_EXPIRED;
                        break;
                    }
                }
            }
            jsonMapper.writeValue(response.getOutputStream(),
                    ApiResponse.onFailure(authError, null));
        };

        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/companies/login", "/api/v1/auth/employees/login",
                                "/api/v1/auth/employees/network",
                                "/api/v1/companies/signup",
                                "/api/v1/companies/signup/**",
                                "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/loans", "/api/v1/loans/{loanId}")
                        .hasAnyRole("REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/credit-infos", "/api/v1/credit-infos/logs")
                                .hasRole("REVIEWER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/companies/{companyId}/credit-infos").hasRole("REVIEWER")
                        .requestMatchers(orderRegistration, orderAcceptance, deliveryRegistration,
                                receiptConfirmation, paymentRegistration, paymentConfirmation, paymentNotReceived,
                                orderCancellation, orderRejection).hasRole("COMPANY")
                        .requestMatchers("/api/v1/employees/review/dashboard").hasAnyRole("ADMIN", "REVIEWER")
                        .requestMatchers("/api/v1/employees/review/**").hasRole("REVIEWER")
                        .requestMatchers(employeeOperationsEndpoints).hasRole("ADMIN")
                        .requestMatchers("/api/v1/employees/**").hasAnyRole("ADMIN", "REVIEWER")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter))
                        .authenticationEntryPoint(authenticationEntryPoint))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler((request, response, error) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            jsonMapper.writeValue(response.getOutputStream(),
                                    ApiResponse.onFailure(AuthErrorCode.ACCESS_DENIED, null));
                        }));
        return http.build();
    }
}
