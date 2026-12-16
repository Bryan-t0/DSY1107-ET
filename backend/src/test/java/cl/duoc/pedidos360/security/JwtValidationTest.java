package cl.duoc.pedidos360.security;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.assertThat;

class JwtValidationTest {
    private static final String ISSUER = "https://cognito-idp.us-east-1.amazonaws.com/test_pool";
    private static final String CLIENT = "test-client";
    private SecurityConfig security;

    @BeforeEach void setup() {
        security = new SecurityConfig();
        ReflectionTestUtils.setField(security, "issuer", ISSUER);
        ReflectionTestUtils.setField(security, "clientId", CLIENT);
    }

    private Jwt jwt(String issuer, String client, String use, Instant expiration, List<String> audiences) {
        var builder = Jwt.withTokenValue("test-token").header("alg","RS256").issuer(issuer)
            .subject("usuario-test").issuedAt(Instant.now().minusSeconds(600)).expiresAt(expiration)
            .claim("client_id",client).claim("token_use", use).claim("scope","openid")
            .claim("cognito:groups", List.of("APROBADOR"));
        if (audiences != null) builder.audience(audiences);
        return builder.build();
    }

    @Test void acceptsCognitoAccessTokenForCorrectClientAndIssuer() {
        var valid = jwt(ISSUER, CLIENT, "access", Instant.now().plusSeconds(300), null);
        assertThat(security.tokenValidator().validate(valid).hasErrors()).isFalse();
        assertThat(security.jwtAuthenticationConverter().convert(valid).getAuthorities())
            .extracting(a -> a.getAuthority()).contains("ROLE_APROBADOR", "SCOPE_openid");
    }
    @Test void rejectsExpiredTokenWrongIssuerWrongClientAndIdToken() {
        var future = Instant.now().plusSeconds(300);
        for (Jwt invalid : List.of(
            jwt(ISSUER, CLIENT, "access", Instant.now().minusSeconds(300), null),
            jwt("https://incorrect.example", CLIENT, "access", future, null),
            jwt(ISSUER, "other-client", "access", future, null),
            jwt(ISSUER, CLIENT, "id", future, null),
            jwt(ISSUER, CLIENT, "access", future, List.of("other-client")))) {
            assertThat(security.tokenValidator().validate(invalid).hasErrors()).isTrue();
        }
    }
}
