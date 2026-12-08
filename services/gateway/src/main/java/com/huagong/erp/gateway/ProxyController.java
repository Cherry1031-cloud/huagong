package com.huagong.erp.gateway;

import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;

import java.net.URI;
import reactor.core.publisher.Mono;

@RestController
public class ProxyController {

    private final WebClient client;
    private final UpstreamRouter router;

    public ProxyController(UpstreamRouter router) {
        this.router = router;
        this.client = WebClient.builder().build();
    }

    @RequestMapping("/api/**")
    public Mono<Void> proxy(ServerWebExchange exchange) {
        String path = exchange.getRequest().getURI().getRawPath();
        String query = exchange.getRequest().getURI().getRawQuery();
        String upstream = router.resolve(path);
        String target = upstream.replaceAll("/+$", "")
                + path + (query == null ? "" : "?" + query);

        // The raw query is already percent-encoded; passing a URI avoids the
        // template encoder double-encoding non-ASCII values (%E6 -> %25E6).
        return client.method(exchange.getRequest().getMethod())
                .uri(URI.create(target))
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
