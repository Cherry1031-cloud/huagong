package com.huagong.erp.common.config;

import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.idempotency.IdempotencyFilter;
import com.huagong.erp.common.idempotency.IdempotencyService;
import com.huagong.erp.platform.auth.security.JwtAuthenticationFilter;
import com.huagong.erp.platform.auth.security.JwtService;
import com.huagong.erp.platform.auth.security.LoginUserService;
import com.huagong.erp.platform.auth.security.TokenBlacklistService;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.openapi.security.OpenApiKeyFilter;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(
            JwtService jwtService,
            TokenBlacklistService blacklistService,
            SysUserMapper userMapper,
            LoginUserService loginUserService,
            SysMenuMapper menuMapper,
            com.huagong.erp.platform.tenant.mapper.SysTenantMapper tenantMapper,
            com.huagong.erp.platform.auth.mfa.mapper.SysUserMfaMapper mfaMapper,
            ObjectMapper objectMapper) {
        return new JwtAuthenticationFilter(
                jwtService, blacklistService, userMapper, loginUserService, menuMapper, tenantMapper,
                mfaMapper, objectMapper);
    }

    @Bean
    public OpenApiKeyFilter openApiKeyFilter(
            com.huagong.erp.platform.openapi.service.ApiKeyService apiKeyService,
            ObjectMapper objectMapper,
            org.springframework.data.redis.core.StringRedisTemplate redisTemplate) {
        return new OpenApiKeyFilter(apiKeyService, objectMapper, redisTemplate);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectMapper objectMapper,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            OpenApiKeyFilter openApiKeyFilter,
            IdempotencyService idempotencyService) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info",
                                "/actuator/prometheus",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/webjars/**",
                                "/api/v1/auth/login",
                                "/api/v1/auth/mfa/verify",
                                "/api/v1/auth/webauthn/login",
                                "/api/v1/auth/webauthn/login/options",
                                "/api/v1/auth/refreshToken",
                                "/api/v1/route/getConstantRoutes",
                                "/api/v1/public/**",
                                "/api/open/**",
                                "/internal/**"
                        ).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) ->
                                writeJson(response, objectMapper, Result.fail(ErrorCode.LOGOUT)))
                        .accessDeniedHandler((request, response, ex) ->
                                writeJson(response, objectMapper, Result.fail(ErrorCode.FORBIDDEN))))
                .addFilterBefore(openApiKeyFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new IdempotencyFilter(idempotencyService, objectMapper),
                        JwtAuthenticationFilter.class);
        return http.build();
    }

    private static void writeJson(HttpServletResponse response, ObjectMapper objectMapper, Result<?> body)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), body);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of(
                "http://localhost", "http://localhost:*",
                "http://127.0.0.1", "http://127.0.0.1:*",
                "https://localhost", "https://localhost:*",
                "capacitor://localhost", "ionic://localhost"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
