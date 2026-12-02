package wonit.chainone.backend.global.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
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
        var signupList = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET,
                "/api/v1/employees/companies/signups");
        var signupDetail = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET,
                "/api/v1/employees/companies/{companyId}/signup");
        var signupApproval = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST,
                "/api/v1/employees/companies/{companyId}/approve");
        var signupRejection = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST,
                "/api/v1/employees/companies/{companyId}/reject");
        var accountList = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET,
                "/api/v1/employees/companies/locks");
        var accountUnlock = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST,
                "/api/v1/employees/companies/{companyId}/unlock");
        var employeeOperationsEndpoints = new OrRequestMatcher(
                signupList, signupDetail, signupApproval, signupRejection, accountList, accountUnlock,
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/employees/logs"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.PUT, "/api/v1/employees/settings"));
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, error) -> {
            AuthErrorCode code = AuthErrorCode.TOKEN_INVALID;
            if (employeeOperationsEndpoints.matches(request)) {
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
