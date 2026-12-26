package com.camiyoca.app.live;

import org.junit.Test;
import static org.junit.Assert.*;

public class RoomSyncTest {
    private final RoomSync sync = new RoomSync();

    @Test public void rejectedFixRequiresReadEvenWhenGpsIsFresh() {
        sync.receivedSnapshot();
        assertTrue(sync.shouldSendLocation(true, true));
        sync.invalidate();
        assertFalse(sync.shouldSendLocation(true, true));
        assertFalse(sync.shouldSendLocation(true, true));
        sync.receivedSnapshot();
        assertFalse(sync.shouldSendLocation(false, true));
    }

    @Test public void resumingOnlySendsAfterAnActiveSnapshotAndFreshLocation() {
        assertFalse(sync.shouldSendLocation(true, true));
        sync.receivedSnapshot();
        assertFalse(sync.shouldSendLocation(true, false));
        assertTrue(sync.shouldSendLocation(true, true));
        sync.invalidate();
        assertFalse(sync.shouldSendLocation(true, true));
        sync.receivedSnapshot();
        assertTrue(sync.shouldSendLocation(true, true));
    }

    @Test public void websocketGpsThrottlePreventsDuplicateRapidUpdatesAndResetsOnReconnect() {
        sync.receivedSnapshot();
        assertTrue(sync.shouldSendLocationAt(true, true, 1_000L, 900L));
        sync.markLocationSent(1_000L);
        assertFalse(sync.shouldSendLocationAt(true, true, 1_500L, 900L));
        assertTrue(sync.shouldSendLocationAt(true, true, 1_900L, 900L));
        sync.resetCadence();
        assertTrue(sync.shouldSendLocationAt(true, true, 1_950L, 900L));
    }
}
