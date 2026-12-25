package com.camiyoca.app.room;

import android.content.Context;

import androidx.annotation.StringRes;

import com.camiyoca.app.CamiYocaApp;
import com.camiyoca.app.R;
import com.camiyoca.app.account.Account;
import com.camiyoca.app.game.Clock;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.RoomCode;
import com.camiyoca.app.game.TagRange;
import com.camiyoca.app.match.Round;
import com.camiyoca.app.ui.ScreenData;

/** Menerjemahkan akun, room, dan ronde menjadi isi layar. */
public final class RoomData implements ScreenData {
    private static final int ROUND_SECONDS = 600;

    private final Context context;
    private final CamiYocaApp app;
    private final Room room;
    private Account account;

    /** null di luar ronde kejar-kejaran. */
    public Round round;
    public boolean agreed;
    public boolean zoneMoving;

    public RoomData(Context context, CamiYocaApp app) {
        this.context = context;
        this.app = app;
        room = app.room();
        refreshAccount();
    }

    public void refreshAccount() {
        account = app.session().account();
    }

    public Account account() {
        return account;
    }

    @Override
    public CharSequence text(String key) {
        switch (key) {
            case "playerName":
                return account.name;
            case "lobbyName":
                return context.getString(R.string.you_suffix, account.name);
            case "email":
                return account.email;
            case "statPlayed":
                return String.valueOf(account.played);
            case "statWon":
                return String.valueOf(account.won);
            case "statTags":
                return String.valueOf(account.tags);
            case "mode":
                return string(room.mode.label);
            case "modeRule":
                return string(room.mode.rule);
            case "radarInterval":
                return string(room.mode.hasRadar() ? R.string.radar_interval : R.string.radar_disabled);
            case "swapLabel":
                return string(room.swapRoles ? R.string.switch_on : R.string.switch_off);
            case "tagRange":
                return string(room.tagRange.label);
            case "radiusLabel":
                return context.getString(R.string.radius_label, room.zone.meters());
            case "hunterName":
                return round.youStartedHunting ? account.name : string(R.string.player_raka);
            case "runnerName":
                return round.youStartedHunting ? string(R.string.player_raka) : account.name;
            case "firstFate":
                return string(round.firstFate);
            case "secondFate":
                return string(round.restFate);
            case "friendFate":
                return string(round.friendFate);
            case "selfFate":
                return string(round.selfFate);
            case "endReason":
                return string(room.mode.endReason);
            case "duration":
                return Clock.format(round.playedSeconds);
            case "timeLeft":
                return Clock.format(ROUND_SECONDS - round.playedSeconds);
            default:
                throw new IllegalArgumentException("Teks tidak dikenal: " + key);
        }
    }

    @Override
    public boolean flag(String key) {
        switch (key) {
            case "agreed":
                return agreed;
            case "notAgreed":
                return !agreed;
            case "codeIncomplete":
                return room.code.length() != RoomCode.LENGTH;
            case "shuffled":
                return room.shuffled;
            case "rangeNear":
                return room.tagRange == TagRange.NEAR;
            case "rangeMid":
                return room.tagRange == TagRange.MID;
            case "rangeFar":
                return room.tagRange == TagRange.FAR;
            case "swapOn":
                return room.swapRoles;
            case "swapOff":
                return !room.swapRoles;
            case "radius50":
                return room.zone.meters() == 50;
            case "radius75":
                return room.zone.meters() == 75;
            case "radius100":
                return room.zone.meters() == 100;
            case "radarOn":
                return room.mode != GameMode.BLACKOUT;
            case "radarOff":
                return room.mode == GameMode.BLACKOUT;
            case "iAmHunter":
                return round.youStartedHunting;
            case "rakaIsHunter":
                return !round.youStartedHunting;
            case "zoneMoving":
                return zoneMoving;
            case "zoneStill":
                return !zoneMoving;
            default:
                throw new IllegalArgumentException("Syarat tidak dikenal: " + key);
        }
    }

    @Override
    public int avatarOf(int player) {
        return room.avatarOf(player);
    }

    private String string(@StringRes int id) {
        return context.getString(id);
    }
}
