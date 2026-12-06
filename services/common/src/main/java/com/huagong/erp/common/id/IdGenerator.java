package com.huagong.erp.common.id;

/**
 * 64-bit time-ordered id: 41-bit millis + 10-bit node + 12-bit sequence.
 */
public class IdGenerator {

    private static final long EPOCH = 1_704_067_200_000L;
    private static final long NODE_BITS = 10;
    private static final long SEQUENCE_BITS = 12;
    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;

    private final long node;
    private long lastMillis = -1;
    private long sequence;

    public IdGenerator(String nodeValue) {
        long parsed;
        try {
            parsed = Long.parseLong(nodeValue);
        } catch (NumberFormatException ex) {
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
