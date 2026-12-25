package com.camiyoca.app.match;

import com.camiyoca.app.R;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.ui.Screen;

/**
 * Urutan kejadian satu ronde. Pertemuan dengan pemain lain masih mengikuti skenario dari
 * dokumen alur, belum dari GPS atau Bluetooth.
 */
public final class MatchFlow {
    private MatchFlow() {
    }

    public static Screen first(Room room) {
        if (room.startsAsHunter()) return Screen.HUNTER;
        return room.mode == GameMode.VIP_ESCORT ? Screen.VIP : Screen.RUNNER;
    }

    /** Layar setelah waktu habis, atau setelah tombol lanjut ditekan. */
    public static Screen next(Screen screen, Room room, Round round) {
        GameMode mode = room.mode;
        switch (screen) {
            // Undian dan waktu kabur
            case HUNTER:
                return Screen.HOLD;
            case RUNNER:
            case VIP:
                return Screen.RUN;
            case RUN:
            case CHANGE:
                return Screen.FREE;
            case HOLD:
                if (room.swapRoles) {
                    round.setHunter(false);
                    round.youStartedHunting = false;
                    return Screen.CHANGE;
                }
                if (!mode.hasRadar()) return Screen.BLIND;
                return mode == GameMode.BATTLE_ROYALE ? Screen.ROYALE : Screen.HUNT;

            // Hunter mengejar
            case ROYALE:
            case HIDDEN:
                return Screen.HUNT;
            case WAVE:
                return Screen.HIDDEN;
            case HUNT:
                return mode.zoneMoves() ? Screen.HUNTER_EDGE : Screen.NEAR;
            case HUNTER_EDGE:
                return Screen.HUNTER_OUTSIDE;
            case HUNTER_OUTSIDE:
                return Screen.HUNTER_INSIDE;
            case HUNTER_INSIDE:
            case BLIND:
                return Screen.NEAR;
            case NEAR:
                round.myTags++;
                if (mode == GameMode.VIP_ESCORT) {
                    round.firstFate = R.string.fate_vip;
                    round.restFate = R.string.fate_active;
                    round.playedSeconds = 80;
                    return Screen.VIP_TAGGED;
                }
                return Screen.CAUGHT;
            case CAUGHT:
            case INFECTED:
                round.myTags++;
                return Screen.TAG_MIRA;
            case TAG_MIRA:
                round.myTags++;
                return Screen.TAG_DITO;
            case TAG_DITO:
                round.myTags++;
                return Screen.TAG_SARI;
            case TAG_SARI:
                return Screen.LAST;
            case LAST:
            case LAST_SCAN:
                return Screen.LAST_NEAR;
            case LAST_NEAR:
                round.myTags++;
                return Screen.LAST_TAG;
            case LAST_TAG:
                round.playedSeconds = 9 * 60 + 24;
                int fate = mode == GameMode.FREEZE_TAG ? R.string.fate_frozen
                        : mode == GameMode.INFECTION ? R.string.fate_hunter : R.string.fate_out;
                round.firstFate = fate;
                round.restFate = fate;
                return mode == GameMode.FREEZE_TAG ? Screen.ALL_FROZEN : Screen.SCORE;
            case VIP_TAGGED:
            case ALL_FROZEN:
                return Screen.SCORE;
            case SWAP:
                return mode.hasRadar() ? Screen.HUNT : Screen.BLIND;

            // Runner bertahan
            case FREE:
                return mode.hasRadar() ? Screen.WARN : Screen.ESCAPED;
            case WARN:
                return afterExposed(room, round);
            case RUNNER_EDGE:
                return Screen.RUNNER_OUTSIDE;
            case RUNNER_OUTSIDE:
                if (mode == GameMode.BATTLE_ROYALE) {
                    round.selfFate = R.string.fate_zone;
                    return Screen.ZONE_OUT;
                }
                return Screen.RUNNER_INSIDE;
            case RUNNER_INSIDE:
                round.friendFate = R.string.fate_tagged;
                return Screen.TAG_FEED;
            case TAG_FEED:
                round.friendFate = R.string.fate_out;
                return Screen.FINISH_RUN;
            case THAW:
                return Screen.SAFE;
            case SAFE:
                return Screen.UNFROZEN;
            case UNFROZEN:
                round.friendFate = R.string.fate_zone;
                return Screen.ZONE_FEED;
            case ZONE_FEED:
                return Screen.FINISH_RUN;
            case OUT:
            case ZONE_OUT:
                return Screen.WATCH_END;
            case FINISH_RUN:
            case WATCH_END:
                return Screen.ESCAPED;
            default:
                throw new IllegalStateException("Tidak ada lanjutan untuk " + screen);
        }
    }

    /** Setelah posisi Runner terlihat Radar, tiap mode punya akibat sendiri. */
    private static Screen afterExposed(Room room, Round round) {
        if (room.swapRoles && !room.hostHunts) {
            round.setHunter(true);
            round.youStartedHunting = true;
            return Screen.SWAP;
        }
        switch (room.mode) {
            case CLOSING_NET:
            case BATTLE_ROYALE:
                return Screen.RUNNER_EDGE;
            case FREEZE_TAG:
                return Screen.THAW;
            case INFECTION:
                round.setHunter(true);
                round.opponent = Player.NAYA;
                return Screen.INFECTED;
            case CLASSIC:
                round.selfFate = R.string.fate_out;
                return Screen.OUT;
            default:
                return Screen.ESCAPED;
        }
    }
}
