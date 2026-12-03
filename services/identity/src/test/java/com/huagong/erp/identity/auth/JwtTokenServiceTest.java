package com.huagong.erp.identity.auth;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private final AuthPrincipal principal = new AuthPrincipal(
            1001, "alice", List.of("R_SALES"), 7, "acme", "SCHEMA");

    @Test
    void accessTokenCarriesTenantAndRoleClaims() {
        JwtTokenService jwt = new JwtTokenService(properties("a-sufficiently-long-test-secret-123456"));

        Claims claims = jwt.parse(jwt.createAccessToken(principal));

        assertThat(claims.getSubject()).isEqualTo("1001");
        assertThat(claims.getIssuer()).isEqualTo("huagong-erp");
        assertThat(claims.get("username", String.class)).isEqualTo("alice");
        assertThat(jwt.tenantIdOf(claims)).isEqualTo(7L);
        assertThat(jwt.tenantCodeOf(claims)).isEqualTo("acme");
        assertThat(jwt.isolationModeOf(claims)).isEqualTo("SCHEMA");
        assertThat(jwt.rolesOf(claims)).containsExactly("R_SALES");
        assertThat(jwt.typeOf(claims)).isEqualTo(JwtTokenService.TYPE_ACCESS);
        assertThat(claims.getId()).isNotBlank();
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void refreshTokenHonoursRememberMeAndType() {
        JwtTokenService jwt = new JwtTokenService(properties("a-sufficiently-long-test-secret-123456"));

        Claims shortLived = jwt.parse(jwt.createRefreshToken(principal, false));
        Claims remembered = jwt.parse(jwt.createRefreshToken(principal, true));

        assertThat(jwt.typeOf(shortLived)).isEqualTo(JwtTokenService.TYPE_REFRESH);
        assertThat(jwt.rememberMeOf(shortLived)).isFalse();
        assertThat(jwt.rememberMeOf(remembered)).isTrue();
        assertThat(remembered.getExpiration()).isAfter(shortLived.getExpiration());
    }

    @Test
    void mfaTokenHasItsOwnType() {
        JwtTokenService jwt = new JwtTokenService(properties("a-sufficiently-long-test-secret-123456"));

        Claims claims = jwt.parse(jwt.createMfaToken(principal, true));

        assertThat(jwt.typeOf(claims)).isEqualTo(JwtTokenService.TYPE_MFA);
        assertThat(jwt.rememberMeOf(claims)).isTrue();
    }

    @Test
    void rejectsShortSecrets() {
        assertThatThrownBy(() -> new JwtTokenService(properties("too-short")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsTokensSignedWithAnotherSecret() {
        JwtTokenService issuer = new JwtTokenService(properties("a-sufficiently-long-test-secret-123456"));
        JwtTokenService verifier = new JwtTokenService(properties("another-sufficiently-long-secret-654321"));

        assertThatThrownBy(() -> verifier.parse(issuer.createAccessToken(principal)))
                .isInstanceOf(RuntimeException.class);
    }

    private static IdentityProperties properties(String secret) {
        return new IdentityProperties(false, false,
                new IdentityProperties.Jwt(secret, "huagong-erp", Duration.ofHours(2),
                        Duration.ofDays(7), Duration.ofDays(30), Duration.ofMinutes(5)),
                null, null);
    }
}
