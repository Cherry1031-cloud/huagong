package com.huagong.erp.gateway;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class UpstreamRouterTest {

    private static final String MONOLITH = "http://backend:8080";
    private static final String IDENTITY = "http://identity:8080";
    private static final String CRM = "http://crm:8080";

    @Test
    void authStaysOnMonolithByDefault() {
        UpstreamRouter router = router(false, Map.of());

        assertThat(router.resolve("/api/v1/auth/login")).isEqualTo(MONOLITH);
        assertThat(router.resolve("/api/v1/auth/refreshToken")).isEqualTo(MONOLITH);
    }

    @Test
    void authMovesToIdentityWhenSwitchIsEnabled() {
        UpstreamRouter router = router(true, Map.of());

        assertThat(router.resolve("/api/v1/auth/login")).isEqualTo(IDENTITY);
        assertThat(router.resolve("/api/v1/auth/mfa/verify")).isEqualTo(IDENTITY);
        assertThat(router.resolve("/api/v1/auth")).isEqualTo(IDENTITY);
    }

    @Test
    void enabledSwitchDoesNotCaptureLookalikePaths() {
        UpstreamRouter router = router(true, Map.of());

        assertThat(router.resolve("/api/v1/authorization/list")).isEqualTo(MONOLITH);
        assertThat(router.resolve("/api/v1/crm/customer")).isEqualTo(MONOLITH);
    }

    @Test
    void serviceSwitchMovesOnlyItsPrefix() {
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("crm", new GatewayProperties.ServiceSwitch(true, CRM))));

        assertThat(router.resolve("/api/v1/crm/customers")).isEqualTo(CRM);
        assertThat(router.resolve("/api/v1/crmx/customers")).isEqualTo(MONOLITH);
        assertThat(router.resolve("/api/v1/sales/contracts")).isEqualTo(MONOLITH);
    }

    @Test
    void salesSwitchMovesSalesPrefix() {
        String sales = "http://sales:8080";
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("sales", new GatewayProperties.ServiceSwitch(true, sales))));

        assertThat(router.resolve("/api/v1/sales/contracts")).isEqualTo(sales);
        assertThat(router.resolve("/api/v1/sales/returns")).isEqualTo(sales);
        assertThat(router.resolve("/api/v1/crm/customers")).isEqualTo(MONOLITH);
    }

    @Test
    void qualitySwitchMovesQualityPrefix() {
        String quality = "http://quality:8080";
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("quality", new GatewayProperties.ServiceSwitch(true, quality))));

        assertThat(router.resolve("/api/v1/quality/inspections")).isEqualTo(quality);
        assertThat(router.resolve("/api/v1/quality/coas")).isEqualTo(quality);
        assertThat(router.resolve("/api/v1/finance/invoices")).isEqualTo(MONOLITH);
    }

    @Test
    void manufacturingSwitchMovesManufacturingPrefix() {
        String manufacturing = "http://manufacturing:8080";
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("manufacturing",
                        new GatewayProperties.ServiceSwitch(true, manufacturing))));

        assertThat(router.resolve("/api/v1/manufacturing/boms")).isEqualTo(manufacturing);
        assertThat(router.resolve("/api/v1/manufacturing/work-orders"))
                .isEqualTo(manufacturing);
        assertThat(router.resolve("/api/v1/quality/inspections")).isEqualTo(MONOLITH);
    }

    @Test
    void sessionsSwitchMovesOnlyTheSessionPrefix() {
        String identity = "http://identity:8080";
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("sessions", new GatewayProperties.ServiceSwitch(true, identity))));

        assertThat(router.resolve("/api/v1/system/sessions")).isEqualTo(identity);
        assertThat(router.resolve("/api/v1/system/sessions/kick-user"))
                .isEqualTo(identity);
        assertThat(router.resolve("/api/v1/system/other")).isEqualTo(MONOLITH);
    }

    @Test
    void permissionsSwitchMovesOnlyTheTemplatePrefix() {
        String identity = "http://identity:8080";
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("permissions",
                        new GatewayProperties.ServiceSwitch(true, identity))));

        assertThat(router.resolve("/api/v1/system/permission-templates"))
                .isEqualTo(identity);
        assertThat(router.resolve("/api/v1/system/permission-templates/1/apply"))
                .isEqualTo(identity);
        assertThat(router.resolve("/api/v1/system/roles")).isEqualTo(identity);
        assertThat(router.resolve("/api/v1/system/roles/1/menus")).isEqualTo(identity);
        assertThat(router.resolve("/api/v1/system/sessions")).isEqualTo(MONOLITH);
    }

    @Test
    void serviceSwitchDefaultsOff() {
        UpstreamRouter router = new UpstreamRouter(properties(true, Map.of(),
                Map.of("crm", new GatewayProperties.ServiceSwitch(false, CRM))));

        assertThat(router.resolve("/api/v1/crm/customers")).isEqualTo(MONOLITH);
    }

    @Test
    void longestPrefixRouteStillWinsOutsideAuth() {
        UpstreamRouter router = router(true, Map.of(
                "/api/v1/report/", "http://report:8080",
                "/api/", "http://legacy:8080"));

        assertThat(router.resolve("/api/v1/report/sales")).isEqualTo("http://report:8080");
        assertThat(router.resolve("/api/v1/crm/customer")).isEqualTo("http://legacy:8080");
    }

    private static UpstreamRouter router(boolean authNativeEnabled, Map<String, String> routes) {
        return new UpstreamRouter(properties(authNativeEnabled, routes, Map.of()));
    }

    private static GatewayProperties properties(boolean authNativeEnabled,
                                                Map<String, String> routes,
                                                Map<String, GatewayProperties.ServiceSwitch> services) {
        return new GatewayProperties(
                MONOLITH,
                "test-secret-at-least-32-bytes-long",
                routes,
                new GatewayProperties.AuthNative(authNativeEnabled, IDENTITY),
                services);
    }
}
