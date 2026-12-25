package com.camiyoca.app.match;

import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;

import com.camiyoca.app.R;
import com.camiyoca.app.account.NameForm;
import com.camiyoca.app.game.Clock;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.Zone;
import com.camiyoca.app.room.RoomActivity;
import com.camiyoca.app.room.RoomData;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Effects;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;

/** Satu ronde kejar-kejaran, dari undian peran sampai layar hasil. */
public final class MatchActivity extends ScreenActivity {
    private static final long OUTSIDE_LIMIT_MS = 10_000;
    private static final float BAR_WIDTH = 348;
    private static final int[] CONTINUE_BUTTONS = {
            R.id.btn_lanjut_berburu, R.id.btn_lihat_peta, R.id.btn_pantau_ronde,
            R.id.btn_lanjut_main, R.id.btn_lihat_hasil_ronde};

    private Room room;
    private Round round;
    private RoomData data;
    private ZoneMotion zone;
    /** Detik yang tertulis di layout sebagai titik awal hitungan layar. */
    private int labelSeconds;
    private boolean online = true;

    private final ConnectivityManager.NetworkCallback connection =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onLost(@NonNull Network network) {
                    runOnUiThread(MatchActivity.this::onConnectionLost);
                }

                @Override
                public void onAvailable(@NonNull Network network) {
                    runOnUiThread(MatchActivity.this::onConnectionBack);
                }
            };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            // Proses sempat dimatikan sistem, jadi ronde lama tidak bisa dilanjutkan.
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        room = app().room();
        room.takeSeats();
        round = new Round(room.startsAsHunter());
        zone = new ZoneMotion(room);
        data = new RoomData(this, app());
        data.round = round;
        show(MatchFlow.first(room), Motion.NONE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(connection);
    }

    @Override
    protected void onStop() {
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(connection);
        super.onStop();
    }

    @Override
    protected ScreenData data() {
        return data;
    }

    @Override
    protected long durationOf(Screen screen) {
        if (screen == Screen.RUNNER_OUTSIDE && room.mode == GameMode.BATTLE_ROYALE) {
            return OUTSIDE_LIMIT_MS;
        }
        return super.durationOf(screen);
    }

    @Override
    protected void onShow(Screen screen, DesignLayout view, boolean resumed) {
        long now = now();
        TextView remaining = find(R.id.waktu_tersisa);
        if (remaining != null) startRoundClock(screen, remaining, resumed, now);
        TextView still = find(R.id.jam_ronde);
        if (still != null) still.setText(Clock.format(round.capClock(Clock.parse(still.getText()))));
        if (find(R.id.btn_keluar) != null) click(R.id.btn_keluar, this::confirmQuit);
        for (int id : CONTINUE_BUTTONS) {
            if (find(id) != null) click(id, () -> advance(screen));
        }
        if (find(R.id.btn_lihat_zona) != null) {
            click(R.id.btn_lihat_zona, () -> showOver(Screen.ZONE_MAP, Motion.UP));
        }

        if (screen == Screen.ZONE_MAP) {
            Zone.Circle full = room.zone.circle(Zone.FULL);
            placeCircle(find(R.id.batas_zona), full);
        } else if (find(R.id.batas_zona) != null) {
            zone.enter(screen, resumed, now);
            placeMap(view, now);
        }
        if (!resumed) {
            Effects.burst(view);
            Effects.dropIn(view, view.group("feed"));
        }
        if (find(R.id.arah_kembali) != null) Effects.bounce(view, find(R.id.arah_kembali));

        switch (screen) {
            case HUNT:
                click(R.id.btn_pakai_radar, () -> useRadar(Screen.WAVE));
                break;
            case LAST:
                click(R.id.btn_pakai_radar, () -> useRadar(Screen.LAST_SCAN));
                find(R.id.btn_pakai_radar).setEnabled(room.mode.hasRadar());
                break;
            case WAVE:
            case LAST_SCAN:
                showMarkers(screen, view);
                if (!resumed) Effects.fadeIn(view.group("revealed"));
                break;
            case HIDDEN:
                setDeadline(now + round.radar.readyIn(now));
                break;
            case LAST_TAG:
                if (round.opponent == Player.NAYA) showNayaTagged(view);
                break;
            case ZONE_MAP:
                click(R.id.btn_kembali, () -> returnToHeld(Motion.DOWN));
                break;
            case RESUME:
                click(R.id.btn_masuk_lagi, () -> returnToHeld(Motion.FADE));
                showConnection();
                click(R.id.btn_tinggalkan_ronde, () -> leave(RESULT_CANCELED));
                break;
            case ESCAPED:
                markLoss(R.id.hasil_teman, round.friendFate);
                markLoss(R.id.hasil_runner, round.selfFate);
                bindResult();
                break;
            case SCORE:
                bindResult();
                break;
            default:
                break;
        }
    }

    // Peta

    private void placeMap(DesignLayout view, long now) {
        Zone.Circle target = zone.target();
        view.shiftAnchors(
                room.zone.centerX() - Zone.DEFAULT_CENTER_X,
                room.zone.centerY() - Zone.DEFAULT_CENTER_Y,
                target.x - Zone.DEFAULT_CENTER_X,
                target.bottom() - 507);
        int meters = room.zone.meters();
        if (meters < 100) {
            float scale = meters == 50 ? .65f : .8f;
            resize(R.id.lokasi_saya, scale);
            resize(R.id.penanda, scale);
            resize(R.id.arah_kamu, scale);
        }
        moveZone(view, now);
    }

    private void resize(@IdRes int id, float scale) {
        View marker = find(id);
        if (marker == null) return;
        marker.setScaleX(scale);
        marker.setScaleY(scale);
    }

    private void moveZone(DesignLayout view, long now) {
        placeCircle(find(R.id.batas_zona), zone.at(now));
        boolean moving = zone.isMoving(now);
        if (moving == data.zoneMoving) return;
        data.zoneMoving = moving;
        view.bind(data);
    }

    private void placeCircle(View boundary, Zone.Circle circle) {
        view().place(boundary, circle.x - circle.radius, circle.y - circle.radius,
                circle.radius * 2, circle.radius * 2);
    }

    private void showMarkers(Screen screen, DesignLayout view) {
        Zone.Circle target = zone.target();
        RadarMarkers.place(view, target);
        resize(R.id.sapuan_radar, Math.max(.32f, (target.radius - 9) / 94));
        if (screen == Screen.LAST_SCAN) {
            view.setPerson(find(R.id.posisi_runner_2), round.opponent.ordinal(), data);
        }
    }

    // Waktu

    /** Layar Hunter memakai satu jam ronde yang terus berjalan. */
    private static boolean usesRoundClock(Screen screen) {
        switch (screen) {
            case HUNT:
            case WAVE:
            case HIDDEN:
            case HUNTER_EDGE:
            case HUNTER_OUTSIDE:
            case HUNTER_INSIDE:
            case NEAR:
            case CAUGHT:
            case LAST:
            case LAST_SCAN:
            case LAST_NEAR:
                return true;
            default:
                return false;
        }
    }

    private void startRoundClock(Screen screen, TextView label, boolean resumed, long now) {
        if (!resumed) labelSeconds = round.capClock(Clock.parse(label.getText()));
        if (!usesRoundClock(screen)) return;
        boolean jumps = screen == Screen.LAST && !resumed
                || (screen == Screen.CAUGHT || screen == Screen.LAST_NEAR)
                && Clock.seconds(round.endsAt - now) > labelSeconds;
        if (round.endsAt == 0 || jumps) round.endsAt = now + labelSeconds * 1000L;
    }

    @Override
    protected boolean isMoving() {
        return data.zoneMoving;
    }

    @Override
    protected void onTick(Screen screen, DesignLayout view, long now, long left) {
        if (usesRoundClock(screen) && round.endsAt <= now) {
            go(Screen.ESCAPED);
            return;
        }
        long length = durationOf(screen);
        if (find(R.id.batas_zona) != null && screen != Screen.ZONE_MAP) moveZone(view, now);
        if (find(R.id.waktu_tersisa) != null) {
            int seconds = usesRoundClock(screen)
                    ? Clock.seconds(round.endsAt - now)
                    : labelSeconds - (int) ((length - left) / 1000);
            setText(R.id.waktu_tersisa, Clock.format(round.capClock(Math.max(0, seconds))));
        }
        String clock = Clock.formatMs(left);
        switch (screen) {
            case HUNTER:
            case RUNNER:
            case VIP:
                countDown(Clock.seconds(left));
                break;
            case HOLD:
            case RUN:
                setText(R.id.hitung_mundur, clock);
                setBar(R.id.sisa_persiapan, 310, left, length);
                break;
            case WAVE:
            case LAST_SCAN:
            case WARN:
                setText(R.id.sisa_radar, getString(R.string.seconds_short, Clock.seconds(left)));
                setBar(R.id.laju_radar, BAR_WIDTH, left, length);
                break;
            case HIDDEN:
                setText(R.id.jeda_radar, clock);
                setText(R.id.tombol_jeda_radar, getString(R.string.radar_wait, clock));
                break;
            case NEAR:
            case LAST_NEAR:
                setBar(R.id.progres_tag, 346, length - left, length);
                break;
            case CAUGHT:
            case TAG_MIRA:
            case TAG_DITO:
            case TAG_SARI:
                setText(R.id.hitung_lanjut, getString(R.string.seconds_short, Clock.seconds(left)));
                break;
            case RUNNER_EDGE:
            case RUNNER_OUTSIDE:
            case RUNNER_INSIDE:
            case HUNTER_EDGE:
            case HUNTER_OUTSIDE:
            case HUNTER_INSIDE:
                long allowed = OUTSIDE_LIMIT_MS - length + left;
                setText(R.id.sisa_kembali, Clock.formatMs(allowed));
                setBar(R.id.waktu_kembali, BAR_WIDTH, allowed, OUTSIDE_LIMIT_MS);
                break;
            case WATCH_END:
                setText(R.id.jam_ronde, clock);
                break;
            default:
                break;
        }
    }

    private void countDown(int seconds) {
        TextView label = find(R.id.detik_mulai);
        String text = String.valueOf(seconds);
        if (seconds == 0 || text.contentEquals(label.getText())) return;
        label.setText(text);
        Effects.pulse(label);
    }

    private void setBar(@IdRes int id, float width, long part, long whole) {
        View bar = find(id);
        if (bar != null) view().setChildWidth(bar, width * part / whole);
    }

    // Alur

    @Override
    protected void onTimeout(Screen screen) {
        advance(screen);
    }

    private void advance(Screen screen) {
        go(MatchFlow.next(screen, room, round));
    }

    private void go(Screen next) {
        if (next == Screen.SCORE || next == Screen.ESCAPED) saveResult(next == Screen.SCORE);
        show(next, motionTo(next));
    }

    private static Motion motionTo(Screen next) {
        switch (next) {
            case WAVE:
            case LAST_SCAN:
            case HIDDEN:
                return Motion.NONE;
            case HOLD:
            case RUN:
            case FREE:
            case UNFROZEN:
                return Motion.FADE;
            case CAUGHT:
            case VIP_TAGGED:
            case ALL_FROZEN:
            case LAST_TAG:
            case INFECTED:
            case SWAP:
            case CHANGE:
            case THAW:
            case SAFE:
            case OUT:
            case WATCH_END:
            case SCORE:
            case ESCAPED:
                return Motion.REVEAL;
            default:
                return Motion.UPDATE;
        }
    }

    private void useRadar(Screen scan) {
        if (room.mode.hasRadar() && round.radar.press(now())) go(scan);
    }

    private void showNayaTagged(DesignLayout view) {
        view.setPerson(find(R.id.ikan_tag), Player.NAYA.ordinal(), data);
        ImageView title = find(R.id.judul_korban);
        title.setImageResource(R.drawable.judul_naya_kena_tag);
        title.setContentDescription(getString(R.string.naya_kena_tag));
        view.place(title, 104, 647, 182, 27);
    }

    // Hasil

    private void saveResult(boolean huntersWon) {
        if (!round.close() || data.account() == null) return;
        app().accounts().addRound(data.account().email, round.isWon(huntersWon), round.myTags);
    }

    private void markLoss(@IdRes int id, int fate) {
        if (fate == R.string.fate_escaped) return;
        this.<TextView>find(id).setTextColor(getColor(R.color.loss));
    }

    private void bindResult() {
        click(R.id.btn_main_lagi, () -> leave(RoomActivity.RESULT_AGAIN));
        click(R.id.btn_ke_beranda, () -> leave(RESULT_CANCELED));
    }

    // Keluar dan koneksi

    private void confirmQuit() {
        DesignLayout sheet = openSheet(R.layout.sheet_quit);
        click(sheet, R.id.btn_lanjut_main, this::closeSheet);
        click(sheet, R.id.btn_keluar_ronde, () -> leave(RESULT_CANCELED));
    }

    /** Titik Runner ikut disembunyikan supaya Radar tidak bisa dilihat lebih dari 5 detik. */
    @Override
    protected void onSheet(boolean open) {
        for (View marker : view().group("revealed")) {
            marker.setVisibility(open ? View.INVISIBLE : View.VISIBLE);
        }
    }

    private void onConnectionLost() {
        online = false;
        if (screen() == Screen.RESUME) showConnection();
        if (isFinishing() || screen() == null || find(R.id.btn_keluar) == null) return;
        if (hasSheet()) closeSheet();
        if (find(R.id.btn_keluar) != null) showOver(Screen.RESUME, Motion.FADE);
    }

    private void onConnectionBack() {
        online = true;
        if (screen() == Screen.RESUME) showConnection();
    }

    /** Ronde baru bisa dilanjutkan setelah jaringan kembali. */
    private void showConnection() {
        setText(R.id.info_koneksi, getString(online
                ? R.string.koneksi_kembali_lanjutkan_ronde_dengan_p : R.string.connection_waiting));
        NameForm.setReady(find(R.id.btn_masuk_lagi), find(R.id.label_masuk_lagi), online);
    }

    @Override
    protected boolean onBack(Screen screen) {
        if (screen == Screen.ZONE_MAP) returnToHeld(Motion.DOWN);
        else if (screen == Screen.SCORE || screen == Screen.ESCAPED) leave(RESULT_CANCELED);
        else if (find(R.id.btn_keluar) != null) confirmQuit();
        return true;
    }

    private void leave(int result) {
        setResult(result);
        finish();
    }
}
