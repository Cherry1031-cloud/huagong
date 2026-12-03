package com.huagong.erp.gateway;

import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
public class ProxyController {

    private final WebClient client;
    private final GatewayProperties properties;

    public ProxyController(GatewayProperties properties) {
        this.properties = properties;
        this.client = WebClient.builder().build();
    }

    @RequestMapping("/api/**")
    public Mono<Void> proxy(ServerWebExchange exchange) {
        String path = exchange.getRequest().getURI().getRawPath();
        String query = exchange.getRequest().getURI().getRawQuery();
        String upstream = properties.routes().entrySet().stream()
                .filter(entry -> path.startsWith(entry.getKey()))
                .filter(entry -> entry.getValue() != null && !entry.getValue().isBlank())
                .max(java.util.Comparator.comparingInt(entry -> entry.getKey().length()))
                .map(java.util.Map.Entry::getValue)
                .orElse(properties.upstream());
        String target = upstream.replaceAll("/+$", "")
                + path + (query == null ? "" : "?" + query);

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
                    return exchange.getResponse().writeWith(
                            response.bodyToFlux(DataBuffer.class));
                });
    }
}
