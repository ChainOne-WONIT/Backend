package wonit.chainone.backend.global.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.SecurityFilterChain;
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

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
        jwtConverter.setJwtGrantedAuthoritiesConverter(authorities);
        var orderList = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/companies/orders");
        var orderDetail = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/companies/orders/{orderId}");
        var orderRegistration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders");
        var orderAcceptance = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/accept");
        var deliveryRegistration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/deliveries");
        var receiptConfirmation = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/deliveries/confirm");
        var paymentRegistration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/payments");
        var paymentConfirmation = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/payments/confirm");
        var paymentNotReceived = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/payments/not-received");
        var orderCancellation = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/cancel");
        var orderRejection = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/companies/orders/{orderId}/reject");
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, error) -> {
            AuthErrorCode code = AuthErrorCode.TOKEN_INVALID;
            if (orderList.matches(request) || orderDetail.matches(request)
                    || orderRegistration.matches(request) || orderAcceptance.matches(request)
                    || deliveryRegistration.matches(request) || receiptConfirmation.matches(request)
                    || paymentRegistration.matches(request) || paymentConfirmation.matches(request)
                    || paymentNotReceived.matches(request) || orderCancellation.matches(request)
                    || orderRejection.matches(request)) {
                if (request.getHeader("Authorization") == null) {
                    code = AuthErrorCode.TOKEN_NOT_EXIST;
                } else if (error.getCause() instanceof JwtValidationException validation
                        && validation.getErrors().stream().anyMatch(detail -> detail.getDescription() != null
                                && detail.getDescription().startsWith("Jwt expired at"))) {
                    code = AuthErrorCode.TOKEN_EXPIRED;
                }
            }
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            jsonMapper.writeValue(response.getOutputStream(),
                    ApiResponse.onFailure(code, null));
        };

        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/companies/login", "/api/v1/auth/employees/login",
                                "/api/v1/companies/signup",
                                "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(orderRegistration, orderAcceptance, deliveryRegistration,
                                receiptConfirmation, paymentRegistration, paymentConfirmation, paymentNotReceived,
                                orderCancellation, orderRejection).hasRole("COMPANY")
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
