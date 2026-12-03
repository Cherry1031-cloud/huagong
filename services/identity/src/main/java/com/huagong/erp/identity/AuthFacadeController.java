package com.huagong.erp.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Temporary auth facade. The identity service owns the auth path while the
 * existing monolith still performs the flows not yet ported. When native auth
 * is enabled, the exact mappings in {@code AuthController} (login, mfa/verify,
 * refreshToken, logout) take precedence and only the remaining paths reach
 * this catch-all proxy.
 */
@RestController
public class AuthFacadeController {

    private final WebClient client;
    private final String authUpstream;

    public AuthFacadeController(@Value("${identity.auth-upstream:http://backend:8080}") String authUpstream) {
        this.authUpstream = authUpstream;
        this.client = WebClient.builder().build();
    }

    @RequestMapping("/api/v1/auth/**")
    public Mono<Void> proxy(ServerWebExchange exchange) {
        String path = exchange.getRequest().getURI().getRawPath();
        String query = exchange.getRequest().getURI().getRawQuery();
        String target = authUpstream.replaceAll("/+$", "") + path + (query == null ? "" : "?" + query);

        return client.method(exchange.getRequest().getMethod())
                .uri(target)
                .headers(headers -> {
                    headers.putAll(exchange.getRequest().getHeaders());
                    headers.remove(HttpHeaders.HOST);
                })
                .body(BodyInserters.fromDataBuffers(exchange.getRequest().getBody()))
                .exchangeToMono(response -> {
                    exchange.getResponse().setStatusCode(response.statusCode());
                    exchange.getResponse().getHeaders().putAll(response.headers().asHttpHeaders());
                    return exchange.getResponse().writeWith(response.bodyToFlux(DataBuffer.class));
                });
    }
}
