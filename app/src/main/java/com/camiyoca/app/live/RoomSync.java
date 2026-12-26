package com.camiyoca.app.live;

/** Reconnect and resolve rejected actions with a read before publishing more GPS fixes. */
final class RoomSync {
    private boolean needsRead = true;

    void receivedSnapshot() {
        needsRead = false;
    }

    void invalidate() {
        needsRead = true;
    }

    boolean shouldSendLocation(boolean tracking, boolean freshFix) {
        return !needsRead && tracking && freshFix;
    }
}
