package com.huagong.erp.identity.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 64-bit, time-ordered id generator for tenant rows inserted by identity
 * (currently login logs). Layout: 41-bit millis + 10-bit node + 12-bit
 * sequence, compatible with the 19-digit ids used by MyBatis-Plus.
 */
@Component
public class IdGenerator {

    private static final long EPOCH = 1_704_067_200_000L; // 2024-01-01T00:00:00Z
    private static final long NODE_BITS = 10;
    private static final long SEQUENCE_BITS = 12;
    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;

    private final long node;
    private long lastMillis = -1;
    private long sequence;

    public IdGenerator(@Value("${IDENTITY_NODE_ID:${HOSTNAME:0}}") String nodeValue) {
        long parsed;
        try {
            parsed = Long.parseLong(nodeValue);
        } catch (NumberFormatException ex) {
            // In Kubernetes HOSTNAME is the pod name; hash it so replicas get
            // different node ids without extra configuration.
            parsed = nodeValue == null ? 0 : nodeValue.hashCode();
        }
        this.node = Math.floorMod(parsed, 1L << NODE_BITS);
    }

    public synchronized long next() {
        long now = System.currentTimeMillis();
        if (now < lastMillis) {
            now = lastMillis;
        }
        if (now == lastMillis) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) {
                now = waitNextMillis(lastMillis);
            }
        } else {
            sequence = 0;
        }
        lastMillis = now;
        return ((now - EPOCH) << (NODE_BITS + SEQUENCE_BITS))
                | (node << SEQUENCE_BITS)
                | sequence;
    }

    private long waitNextMillis(long current) {
        long now = System.currentTimeMillis();
        while (now <= current) {
            Thread.onSpinWait();
            now = System.currentTimeMillis();
        }
        return now;
    }
}
