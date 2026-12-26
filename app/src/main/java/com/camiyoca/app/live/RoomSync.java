package com.camiyoca.app.live;

/** Reconnect and resolve rejected actions with a read before publishing more GPS fixes. */
final class RoomSync {
    private boolean needsRead = true;
    private long lastSentAt = Long.MIN_VALUE;

    void receivedSnapshot() {
        needsRead = false;
    }

    void invalidate() {
        needsRead = true;
    }

    void resetCadence() {
        lastSentAt = Long.MIN_VALUE;
    }

    void markLocationSent(long nowMs) {
        lastSentAt = nowMs;
    }

    boolean shouldSendLocation(boolean tracking, boolean freshFix) {
        return !needsRead && tracking && freshFix;
    }

    boolean shouldSendLocationAt(boolean tracking, boolean freshFix, long nowMs, long minIntervalMs) {
        if (!shouldSendLocation(tracking, freshFix)) return false;
        return lastSentAt == Long.MIN_VALUE || nowMs - lastSentAt >= minIntervalMs;
    }
}
