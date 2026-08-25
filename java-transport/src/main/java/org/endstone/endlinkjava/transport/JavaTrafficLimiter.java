package org.endstone.endlinkjava.transport;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Connection-scoped token bucket that bounds decoded frame count and declared bytes over time.
 */
public final class JavaTrafficLimiter implements JavaFrameDecoder.FrameAdmission {
    private static final double NANOS_PER_SECOND = 1_000_000_000D;

    private final int framesPerSecond;
    private final int burstFrames;
    private final long bytesPerSecond;
    private final long burstBytes;
    private final LongSupplier nanoTime;

    private double frameTokens;
    private double byteTokens;
    private long lastRefill;

    public JavaTrafficLimiter(
            int framesPerSecond,
            int burstFrames,
            long bytesPerSecond,
            long burstBytes
    ) {
        this(framesPerSecond, burstFrames, bytesPerSecond, burstBytes, System::nanoTime);
    }

    JavaTrafficLimiter(
            int framesPerSecond,
            int burstFrames,
            long bytesPerSecond,
            long burstBytes,
            LongSupplier nanoTime
    ) {
        if (framesPerSecond < 1 || burstFrames < 1) {
            throw new IllegalArgumentException("frame rates and bursts must be positive");
        }
        if (bytesPerSecond < 1 || burstBytes < 1) {
            throw new IllegalArgumentException("byte rates and bursts must be positive");
        }
        this.framesPerSecond = framesPerSecond;
        this.burstFrames = burstFrames;
        this.bytesPerSecond = bytesPerSecond;
        this.burstBytes = burstBytes;
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        this.frameTokens = burstFrames;
        this.byteTokens = burstBytes;
        this.lastRefill = nanoTime.getAsLong();
    }

    @Override
    public synchronized boolean allow(int declaredFrameBytes) {
        if (declaredFrameBytes < 1 || declaredFrameBytes > burstBytes) {
            return false;
        }
        refill();
        if (frameTokens < 1D || byteTokens < declaredFrameBytes) {
            return false;
        }
        frameTokens -= 1D;
        byteTokens -= declaredFrameBytes;
        return true;
    }

    @Override
    public synchronized boolean allowDecoded(int declaredFrameBytes, int decodedBytes) {
        if (declaredFrameBytes < 1 || decodedBytes < 1 || decodedBytes > burstBytes) {
            return false;
        }
        refill();
        long additionalBytes = Math.max(0L, (long) decodedBytes - declaredFrameBytes);
        if (byteTokens < additionalBytes) {
            return false;
        }
        byteTokens -= additionalBytes;
        return true;
    }

    private void refill() {
        long now = nanoTime.getAsLong();
        long elapsed = now - lastRefill;
        if (elapsed <= 0) {
            if (elapsed < 0) {
                lastRefill = now;
            }
            return;
        }
        frameTokens = Math.min(
                burstFrames,
                frameTokens + (double) elapsed * framesPerSecond / NANOS_PER_SECOND
        );
        byteTokens = Math.min(
                burstBytes,
                byteTokens + (double) elapsed * bytesPerSecond / NANOS_PER_SECOND
        );
        lastRefill = now;
    }
}
