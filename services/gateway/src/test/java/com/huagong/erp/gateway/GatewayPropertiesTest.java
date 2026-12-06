package com.huagong.erp.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class);

    @Test
    void authNativeSwitchDefaultsToOff() {
        runner.withPropertyValues(
                        "gateway.upstream=http://backend:8080",
                        "gateway.jwt-secret=test-secret-at-least-32-bytes-long")
                .run(context -> {
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.authNative().enabled()).isFalse();
                    assertThat(properties.routes()).isEmpty();
                    assertThat(properties.services()).isEmpty();
                });
    }

    @Test
    void bindsServiceCutoverSwitch() {
        runner.withPropertyValues(
                        "gateway.upstream=http://backend:8080",
                        "gateway.jwt-secret=test-secret-at-least-32-bytes-long",
                        "gateway.services.crm.enabled=true",
                        "gateway.services.crm.uri=http://crm:8080")
                .run(context -> {
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    GatewayProperties.ServiceSwitch crm = properties.services().get("crm");
                    assertThat(crm).isNotNull();
                    assertThat(crm.enabled()).isTrue();
                    assertThat(crm.uri()).isEqualTo("http://crm:8080");
                });
    }

    @Test
    void bindsAuthNativeSwitchAndUri() {
        runner.withPropertyValues(
                        "gateway.upstream=http://backend:8080",
                        "gateway.jwt-secret=test-secret-at-least-32-bytes-long",
                        "gateway.auth-native.enabled=true",
                        "gateway.auth-native.uri=http://identity:8080",
                        "gateway.routes.[/api/v1/report/]=http://report:8080")
                .run(context -> {
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.authNative().enabled()).isTrue();
                    assertThat(properties.authNative().uri()).isEqualTo("http://identity:8080");
                    assertThat(properties.routes()).containsEntry("/api/v1/report/", "http://report:8080");
                });
    }

    @Configuration
    @EnableConfigurationProperties(GatewayProperties.class)
    static class Config {
    }
}
