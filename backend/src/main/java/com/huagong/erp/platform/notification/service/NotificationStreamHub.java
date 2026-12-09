package com.huagong.erp.platform.notification.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * In-process SSE registry for in-app notification push. The frontend keeps its
 * 60-second poll as a fallback, so a dropped stream only costs latency.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationStreamHub {

    private final ObjectMapper objectMapper;
    private final Map<Long, Set<Subscriber>> subscribers = new ConcurrentHashMap<>();

    private record Subscriber(Long userId, Long tenantId, SseEmitter emitter) {
    }

    public SseEmitter subscribe(Long userId, Long tenantId) {
        SseEmitter emitter = new SseEmitter(0L);
        Subscriber subscriber = new Subscriber(userId, tenantId, emitter);
        subscribers.computeIfAbsent(userId, key -> new CopyOnWriteArraySet<>()).add(subscriber);
        Runnable remove = () -> remove(subscriber);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(error -> remove.run());
        try {
            emitter.send(SseEmitter.event().name("ready").data("ok"));
        } catch (Exception ex) {
            remove.run();
        }
        return emitter;
    }

    /** userId == null broadcasts to every connection of the tenant. */
    public void publish(Long tenantId, Long userId, Object payload) {
        Set<Subscriber> targets = subscribers.get(userId);
        if (targets == null || targets.isEmpty()) {
            if (userId != null) {
                return;
            }
            subscribers.values().forEach(set -> publishTo(set, tenantId, null, payload));
            return;
        }
        publishTo(targets, tenantId, userId, payload);
    }

    private void publishTo(Set<Subscriber> targets, Long tenantId, Long userId, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            log.warn("notification serialization failed", ex);
            return;
        }
        for (Subscriber subscriber : targets) {
            if (!subscriber.tenantId().equals(tenantId)) {
                continue;
            }
            if (userId != null && !userId.equals(subscriber.userId())) {
                continue;
            }
            try {
                subscriber.emitter().send(SseEmitter.event().name("notification").data(json));
            } catch (Exception ex) {
                remove(subscriber);
            }
        }
    }

    @Scheduled(fixedDelay = 25_000)
    public void heartbeat() {
        for (Set<Subscriber> set : subscribers.values()) {
            for (Subscriber subscriber : set) {
                try {
                    subscriber.emitter().send(SseEmitter.event().comment("ping"));
                } catch (Exception ex) {
                    remove(subscriber);
                }
            }
        }
    }

    private void remove(Subscriber subscriber) {
        Set<Subscriber> set = subscribers.get(subscriber.userId());
        if (set == null) {
            return;
        }
        set.remove(subscriber);
        if (set.isEmpty()) {
            subscribers.remove(subscriber.userId(), set);
        }
        try {
            subscriber.emitter().complete();
        } catch (Exception ignored) {
            // already closed
        }
    }
}
