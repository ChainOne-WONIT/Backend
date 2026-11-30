package wonit.chainone.backend.global.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtTokenProviderTest {
    @Test
    void issuedTokenCanBeVerifiedWithConfiguredSecret() {
        SecurityConfig config = new SecurityConfig();
        var key = config.jwtSecretKey("a-32-byte-or-longer-test-secret-value");
        var provider = new JwtTokenProvider(config.jwtEncoder(key), 60);

        Jwt jwt = config.jwtDecoder(key).decode(provider.createAccessToken("EMPLOYEE", 7L, "REVIEWER"));

        assertEquals("EMPLOYEE:7", jwt.getSubject());
        assertEquals("EMPLOYEE", jwt.getClaimAsString("accountType"));
        assertEquals("REVIEWER", jwt.getClaimAsString("role"));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        SecurityConfig config = new SecurityConfig();
        var signingKey = config.jwtSecretKey("a-32-byte-or-longer-test-secret-value");
        var verificationKey = config.jwtSecretKey("a-different-32-byte-test-secret-value");
        var provider = new JwtTokenProvider(config.jwtEncoder(signingKey), 60);

        assertThrows(JwtException.class, () -> config.jwtDecoder(verificationKey)
                .decode(provider.createAccessToken("COMPANY", 42L, "COMPANY")));
    }
}
