package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.TenantDataSourceRegistry;
import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import com.huagong.erp.identity.auth.TenantAuthRepository.UserAccount;
import com.huagong.erp.identity.auth.dto.LoginRequest;
import com.huagong.erp.identity.auth.dto.LoginResponse;
import com.huagong.erp.identity.auth.dto.MfaVerifyRequest;
import com.huagong.erp.identity.auth.mfa.MfaService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Native password + TOTP login. Tenant lookup happens on the control plane;
 * users, roles, MFA state and login logs are read/written through the
 * tenant's own data source. No cross-schema joins.
 */
@Service
public class LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);
    private static final String TENANT_UNAVAILABLE = "租户不存在、已停用或已到期";
    private static final String ACCOUNT_DISABLED = "账号已停用";

    private final TenantRepository tenantRepository;
    private final TenantDataSourceRegistry dataSourceRegistry;
    private final TenantAuthRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwt;
    private final MfaService mfaService;
    private final TokenRevocationService revocation;
    private final LoginAttemptService attempts;
    private final LoginRateLimitService rateLimit;
    private final IdGenerator idGenerator;

    public LoginService(
            TenantRepository tenantRepository,
            TenantDataSourceRegistry dataSourceRegistry,
            TenantAuthRepository repository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwt,
            MfaService mfaService,
            TokenRevocationService revocation,
            LoginAttemptService attempts,
            LoginRateLimitService rateLimit,
            IdGenerator idGenerator) {
        this.tenantRepository = tenantRepository;
        this.dataSourceRegistry = dataSourceRegistry;
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
        this.mfaService = mfaService;
        this.revocation = revocation;
        this.attempts = attempts;
        this.rateLimit = rateLimit;
        this.idGenerator = idGenerator;
    }

    public LoginResponse login(LoginRequest request, ClientInfo client) {
        String username = request.userName().trim();
        String tenantCode = StringUtils.hasText(request.tenantCode())
                ? request.tenantCode().trim().toLowerCase() : "default";
        TenantDescriptor tenant = requireActiveTenant(tenantCode);
        JdbcContext context = contextFor(tenant);

        rateLimit.assertAllowed(client.ip());
        String attemptKey = tenant.code() + ":" + username;
        if (attempts.isLocked(attemptKey)) {
            throw AuthException.forbidden("登录失败次数过多，请稍后再试");
        }

        Optional<UserAccount> found = repository.findUserByUsername(context.jdbc, tenant.id(), username);
        if (found.isEmpty() || !passwordMatches(request.password(), found.get().passwordHash())) {
            attempts.onFailure(attemptKey);
            rateLimit.recordFailure(client.ip());
            writeLoginLog(context, username, client, false, "用户名或密码错误");
            throw AuthException.unauthorized();
        }

        UserAccount user = found.get();
        if (user.status() != 1) {
            rateLimit.recordFailure(client.ip());
            writeLoginLog(context, username, client, false, ACCOUNT_DISABLED);
            throw AuthException.forbidden(ACCOUNT_DISABLED);
        }

        attempts.onSuccess(attemptKey);
        AuthPrincipal principal = principalOf(context, user);
        boolean rememberMe = Boolean.TRUE.equals(request.rememberMe());

        if (mfaService.isEnabled(context.jdbc, tenant.id(), user.id())) {
            // Password verified; defer the success log until the second factor.
            return LoginResponse.mfaChallenge(jwt.createMfaToken(principal, rememberMe));
        }

        touchLogin(context, user.id(), client.ip());
        writeLoginLog(context, username, client, true, "登录成功");
        return LoginResponse.tokens(
                jwt.createAccessToken(principal),
                jwt.createRefreshToken(principal, rememberMe),
                tenant.mfaRequired());
    }

    public LoginResponse verifyMfa(MfaVerifyRequest request, ClientInfo client) {
        Claims claims = parseOrLogout(request.mfaToken());
        if (!JwtTokenService.TYPE_MFA.equals(jwt.typeOf(claims))
                || revocation.isRevoked(claims.getId())) {
            throw AuthException.logout();
        }

        long tenantId = jwt.tenantIdOf(claims);
        TenantDescriptor tenant = requireMatchingTenant(jwt.tenantCodeOf(claims), tenantId);
        JdbcContext context = contextFor(tenant);

        long userId = subjectOf(claims);
        UserAccount user = repository.findUserById(context.jdbc, tenant.id(), userId)
                .filter(account -> account.status() == 1)
                .orElseThrow(AuthException::logout);

        String attemptKey = "mfa:" + tenant.id() + ":" + userId;
        if (attempts.isLocked(attemptKey)) {
            throw AuthException.forbidden("动态验证码错误次数过多，请稍后再试");
        }
        if (!mfaService.verifyLogin(context.jdbc, tenant.id(), userId, request.code())) {
            attempts.onFailure(attemptKey);
            writeLoginLog(context, user.username(), client, false, "动态验证码错误");
            throw AuthException.unauthorized("动态验证码不正确");
        }

        attempts.onSuccess(attemptKey);
        revocation.revoke(claims.getId(), claims.getExpiration());
        touchLogin(context, user.id(), client.ip());
        writeLoginLog(context, user.username(), client, true, "登录成功");

        AuthPrincipal principal = principalOf(context, user);
        boolean rememberMe = jwt.rememberMeOf(claims);
        return LoginResponse.tokens(
                jwt.createAccessToken(principal),
                jwt.createRefreshToken(principal, rememberMe));
    }

    public LoginResponse refresh(String refreshToken) {
        Claims claims = parseOrLogout(refreshToken);
        if (!JwtTokenService.TYPE_REFRESH.equals(jwt.typeOf(claims))
                || revocation.isRevoked(claims.getId())) {
            throw AuthException.logout();
        }

        long tenantId = jwt.tenantIdOf(claims);
        TenantDescriptor tenant = requireMatchingTenant(jwt.tenantCodeOf(claims), tenantId);
        JdbcContext context = contextFor(tenant);

        UserAccount user = repository.findUserById(context.jdbc, tenant.id(), subjectOf(claims))
                .filter(account -> account.status() == 1)
                .orElseThrow(AuthException::logout);

        // Rotation: the presented refresh token is single-use.
        revocation.revoke(claims.getId(), claims.getExpiration());
        AuthPrincipal principal = principalOf(context, user);
        return LoginResponse.tokens(
                jwt.createAccessToken(principal),
                jwt.createRefreshToken(principal, jwt.rememberMeOf(claims)));
    }

    public void logout(String accessToken, String refreshToken) {
        revokeQuietly(accessToken);
        revokeQuietly(refreshToken);
    }

    private AuthPrincipal principalOf(JdbcContext context, UserAccount user) {
        List<String> roles = repository.findRoleCodes(context.jdbc, context.tenant.id(), user.id());
        return new AuthPrincipal(user.id(), user.username(), roles,
                context.tenant.id(), context.tenant.code(), context.tenant.isolationMode());
    }

    private TenantDescriptor requireActiveTenant(String code) {
        return tenantRepository.findByCode(code)
                .filter(TenantDescriptor::active)
                .orElseThrow(() -> AuthException.forbidden(TENANT_UNAVAILABLE));
    }

    /**
     * Resolves the tenant from a token. Tokens minted before the cutover carry
     * tenantId but not tenantCode; fall back to the control-plane id so
     * outstanding refresh/MFA tokens keep working across the switch.
     */
    private TenantDescriptor requireMatchingTenant(String code, long tenantId) {
        if (tenantId <= 0) {
            throw AuthException.logout();
        }
        Optional<TenantDescriptor> found = StringUtils.hasText(code)
                ? tenantRepository.findByCode(code).filter(tenant -> tenant.id() == tenantId)
                : tenantRepository.findById(tenantId);
        return found.filter(TenantDescriptor::active)
                .orElseThrow(() -> AuthException.forbidden(TENANT_UNAVAILABLE));
    }

    private JdbcContext contextFor(TenantDescriptor tenant) {
        DataSource dataSource = dataSourceRegistry.forTenant(tenant);
        return new JdbcContext(tenant, new org.springframework.jdbc.core.JdbcTemplate(dataSource));
    }

    private Claims parseOrLogout(String token) {
        try {
            return jwt.parse(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw AuthException.logout();
        }
    }

    private long subjectOf(Claims claims) {
        try {
            return Long.parseLong(claims.getSubject());
        } catch (NumberFormatException ex) {
            throw AuthException.logout();
        }
    }

    private boolean passwordMatches(String raw, String hash) {
        return hash != null && !hash.isBlank() && passwordEncoder.matches(raw, hash);
    }

    private void touchLogin(JdbcContext context, long userId, String ip) {
        try {
            repository.touchLogin(context.jdbc, context.tenant.id(), userId, ip, LocalDateTime.now());
        } catch (RuntimeException ex) {
            log.warn("failed to update last login for user {}: {}", userId, ex.getMessage());
        }
    }

    private void revokeQuietly(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            Claims claims = jwt.parse(token);
            revocation.revoke(claims.getId(), claims.getExpiration());
        } catch (JwtException | IllegalArgumentException ignored) {
            // Expired or malformed tokens are already unusable.
        }
    }

    private void writeLoginLog(JdbcContext context, String username, ClientInfo client,
                               boolean success, String message) {
        try {
            repository.insertLoginLog(context.jdbc, idGenerator.next(), context.tenant.id(), username,
                    truncate(client.ip(), 64), truncate(client.userAgent(), 500),
                    success, truncate(message, 255), LocalDateTime.now());
        } catch (RuntimeException ex) {
            // Never turn a logging failure into a login failure.
            log.error("failed to write login log for user {}: {}", username, ex.getMessage());
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private record JdbcContext(TenantDescriptor tenant, org.springframework.jdbc.core.JdbcTemplate jdbc) {
    }
}
