package com.camiyoca.app.match;

import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.Zone;
import com.camiyoca.app.ui.Screen;

/** Menentukan ukuran zona tiap layar dan menganimasikan penyusutannya. */
final class ZoneMotion {
    static final long SHRINK_MS = 3_500;
    private static final long SETTLE_MS = 200;
    /** Zona mulai menyusut menjelang akhir layar Hunter. */
    private static final long HUNT_DELAY_MS = 11_200;

    private final Room room;
    private int reached = Zone.FULL;
    private Screen shownOn;
    private Zone.Circle origin;
    private Zone.Circle target;
    private long beganAt;

    ZoneMotion(Room room) {
        this.room = room;
    }

    void enter(Screen screen, boolean resumed, long now) {
        boolean net = room.mode == GameMode.CLOSING_NET;
        boolean royale = room.mode == GameMode.BATTLE_ROYALE;
        int end = stageFor(screen, net, royale);
        int from = end;
        if (screen == Screen.WAVE && net
                || screen == Screen.WARN && (net || royale)
                || screen == Screen.ROYALE && royale) from = reached;
        if (net && (screen == Screen.LAST || screen == Screen.HUNT && reached == Zone.SHRUNK)) {
            from = Zone.SHRUNK;
        }
        int to = screen == Screen.HUNT && net ? Zone.SHRUNK : end;

        boolean continues = resumed && shownOn == screen
                || screen == Screen.WAVE && shownOn == Screen.HUNT
                || screen == Screen.HIDDEN && shownOn == Screen.WAVE
                || screen == Screen.LAST_SCAN && shownOn == Screen.LAST;
        if (!continues) {
            origin = room.zone.circle(from);
            beganAt = now + (screen == Screen.HUNT ? HUNT_DELAY_MS : SETTLE_MS);
        }
        target = room.zone.circle(to);
        shownOn = screen;
        reached = to;
    }

    /** Ukuran akhir dalam persen untuk tiap layar. */
    private static int stageFor(Screen screen, boolean net, boolean royale) {
        boolean start = screen == Screen.RUN || screen == Screen.HOLD
                || screen == Screen.FREE || screen == Screen.BLIND;
        if (royale) return start ? Zone.FULL : Zone.ROYALE;
        if (!net) return Zone.FULL;
        switch (screen) {
            case RUN:
            case HOLD:
            case FREE:
            case BLIND:
            case HUNT:
            case ROYALE:
                return Zone.FULL;
            case LAST:
            case LAST_SCAN:
            case LAST_NEAR:
                return Zone.FINAL;
            default:
                return Zone.SHRUNK;
        }
    }

    Zone.Circle target() {
        return target;
    }

    boolean isMoving(long now) {
        return !origin.sameAs(target) && now >= beganAt && now < beganAt + SHRINK_MS;
    }

    Zone.Circle at(long now) {
        float progress = Math.max(0, Math.min(1, (now - beganAt) / (float) SHRINK_MS));
        return origin.towards(target, progress);
    }
}
