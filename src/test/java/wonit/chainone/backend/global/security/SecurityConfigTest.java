package wonit.chainone.backend.global.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = SecurityConfigTest.ProtectedController.class)
@ContextConfiguration(classes = SecurityConfigTest.TestApplication.class)
@Import({SecurityConfig.class, SecurityConfigTest.ProtectedController.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class SecurityConfigTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;

    @Test
    void missingTokenUsesCommonJsonResponse() throws Exception {
        mockMvc.perform(get("/api/v1/test/protected"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
    }

    @Test
    void employeeNetworkIsAccessibleBeforeLogin() throws Exception {
        mockMvc.perform(get("/api/v1/auth/employees/network"))
                .andExpect(status().isOk())
                .andExpect(content().string("ok"));
    }

    @Test
    void invalidBearerTokenUsesCommonJsonResponse() throws Exception {
        mockMvc.perform(get("/api/v1/test/protected")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    @Test
    void expiredBearerTokenUsesExpiredCode() throws Exception {
        Instant yesterday = Instant.now().minusSeconds(86400);
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject("EMPLOYEE:2")
                        .issuedAt(yesterday.minusSeconds(3600)).expiresAt(yesterday)
                        .claim("accountType", "EMPLOYEE").claim("role", "REVIEWER").build()))
                .getTokenValue();

        mockMvc.perform(get("/api/v1/test/protected")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void companyTokenCannotAccessEmployeeReview() throws Exception {
        String token = new JwtTokenProvider(jwtEncoder, 60)
                .createAccessToken("COMPANY", 1L, "COMPANY");

        mockMvc.perform(get("/api/v1/employees/review/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void reviewerTokenCanAccessEmployeeReview() throws Exception {
        String token = new JwtTokenProvider(jwtEncoder, 60)
                .createAccessToken("EMPLOYEE", 2L, "REVIEWER");

        mockMvc.perform(get("/api/v1/employees/review/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string("ok"));
    }

    @Test
    void adminTokenCanAccessReviewDashboard() throws Exception {
        String token = new JwtTokenProvider(jwtEncoder, 60)
                .createAccessToken("EMPLOYEE", 2L, "ADMIN");

        mockMvc.perform(get("/api/v1/employees/review/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @RestController
    static class ProtectedController {
        @GetMapping("/api/v1/test/protected")
        String protectedResource() {
            return "ok";
        }

        @GetMapping("/api/v1/employees/review/dashboard")
        String employeeReviewDashboard() {
            return "ok";
        }

        @GetMapping("/api/v1/auth/employees/network")
        String employeeNetwork() {
            return "ok";
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
