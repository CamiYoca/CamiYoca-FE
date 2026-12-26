package com.camiyoca.app.room;

import android.app.Activity;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.location.LocationManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IdRes;
import androidx.annotation.StringRes;
import androidx.core.app.ActivityOptionsCompat;
import androidx.core.view.ViewCompat;

import com.camiyoca.app.BuildConfig;
import com.camiyoca.app.R;
import com.camiyoca.app.account.AccountActivity;
import com.camiyoca.app.account.NameForm;
import com.camiyoca.app.account.OnlineAccount;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.RoomCode;
import com.camiyoca.app.game.TagRange;
import com.camiyoca.app.game.Zone;
import com.camiyoca.app.impostor.ImpostorActivity;
import com.camiyoca.app.match.MatchActivity;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.FieldError;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;

import java.util.Locale;

/** Beranda, profil, pengaturan room, dan lobi. */
public final class RoomActivity extends ScreenActivity {
    /** Hasil dari activity ronde: kembali ke lobi untuk main lagi. */
    public static final int RESULT_AGAIN = Activity.RESULT_FIRST_USER;
    /** Hasil dari Impostor: kembali ke pilihan mode. */
    public static final int RESULT_MODES = Activity.RESULT_FIRST_USER + 1;

    private RoomData data;
    private Room room;
    private boolean renaming;
    /** Tujuan setelah pemain menyetujui aturan aman. */
    private Screen afterSafety = Screen.MODES;

    private final ActivityResultLauncher<Intent> rounds = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), this::onRoundClosed);

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        room = app().room();
        data = new RoomData(this, app());
        if (data.account() == null) {
            openFrom(AccountActivity.class);
            return;
        }
        show(Screen.HOME, Motion.NONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (screen() == Screen.HOME) showDeviceStatus();
    }

    @Override
    protected ScreenData data() {
        return data;
    }

    @Override
    protected void onShow(Screen screen, DesignLayout view, boolean resumed) {
        if (find(R.id.btn_kembali) != null) click(R.id.btn_kembali, () -> onBack(screen));
        switch (screen) {
            case HOME:
                room.leaveSeats();
                data.refreshAccount();
                view.bind(data);
                showDeviceStatus();
                click(R.id.btn_profil_pemain, () -> show(Screen.PROFILE, Motion.FORWARD));
                click(R.id.btn_buat_room, () -> openRoom(true, Screen.MODES));
                click(R.id.btn_gabung_room, () -> openRoom(false, Screen.JOIN));
                break;
            case PROFILE:
                click(R.id.btn_ubah_nama, () -> show(Screen.EDIT, Motion.FORWARD));
                click(R.id.btn_keluar_akun, () -> show(Screen.LOGOUT, Motion.UP));
                break;
            case EDIT:
                NameForm.bind(view, data.account().name, this::rename);
                break;
            case LOGOUT:
                click(R.id.btn_tetap_masuk, () -> show(Screen.PROFILE, Motion.DOWN));
                click(R.id.btn_keluar_akun, this::logOut);
                break;
            case SAFETY:
                click(R.id.btn_persetujuan, () -> {
                    data.agreed = !data.agreed;
                    showAgreement();
                });
                click(R.id.btn_lanjut, this::acceptSafety);
                showAgreement();
                break;
            case MODES:
                room.leaveSeats();
                bindModes();
                break;
            case CONFIG:
                bindRange(R.id.btn_0_3_m, TagRange.NEAR);
                bindRange(R.id.btn_1_meter, TagRange.MID);
                bindRange(R.id.btn_2_meter, TagRange.FAR);
                click(R.id.btn_tukar_peran, () -> {
                    room.swapRoles = !room.swapRoles;
                    showSwap();
                });
                click(R.id.btn_atur_zona, () -> show(Screen.DRAW, Motion.FORWARD));
                showRange();
                showSwap();
                break;
            case DRAW:
                bindZoneEditor();
                break;
            case ZONE:
                placeBoundary();
                click(R.id.btn_buka_lobi, () -> show(Screen.LOBBY, Motion.FORWARD));
                break;
            case LOBBY:
            case READY:
                takeSeats();
                click(R.id.btn_undangan, () -> showOver(Screen.INVITE, Motion.UP));
                click(R.id.btn_edit, () -> show(Screen.CONFIG, Motion.BACK));
                if (screen == Screen.READY) click(R.id.btn_mulai_ronde, this::startRound);
                break;
            case JOIN:
                room.leaveSeats();
                bindCode();
                break;
            case SCAN:
                click(R.id.btn_gabung_room, this::enterRoom);
                break;
            case GUEST:
                takeSeats();
                click(R.id.btn_saya_siap, () -> show(Screen.WAIT, Motion.UPDATE));
                break;
            case WAIT:
                takeSeats();
                break;
            case INVITE:
                break;
            default:
                throw new IllegalStateException("Bukan layar room: " + screen);
        }
    }

    @Override
    protected void onTimeout(Screen screen) {
        if (screen == Screen.LOBBY) show(Screen.READY, Motion.UPDATE);
        else if (screen == Screen.WAIT) startRound();
    }

    @Override
    protected boolean onBack(Screen screen) {
        switch (screen) {
            case HOME:
                return false;
            case EDIT:
                show(Screen.PROFILE, Motion.BACK);
                return true;
            case LOGOUT:
                show(Screen.PROFILE, Motion.DOWN);
                return true;
            case CONFIG:
                show(Screen.MODES, Motion.BACK);
                return true;
            case DRAW:
                show(Screen.CONFIG, Motion.BACK);
                return true;
            case ZONE:
                show(Screen.DRAW, Motion.BACK);
                return true;
            case LOBBY:
            case READY:
                show(Screen.ZONE, Motion.BACK);
                return true;
            case INVITE:
                returnToHeld(Motion.DOWN);
                return true;
            case SCAN:
                show(Screen.JOIN, Motion.BACK);
                return true;
            default:
                show(Screen.HOME, Motion.BACK);
                return true;
        }
    }

    // Profil

    private void rename(String name) {
        if (renaming) return;
        if (BuildConfig.FIREBASE_ENABLED) {
            renaming = true;
            DesignLayout form = view();
            OnlineAccount.sync(app(), name).addOnCompleteListener(result -> {
                renaming = false;
                if (isDestroyed() || isFinishing()) return;
                if (!result.isSuccessful()) {
                    Toast.makeText(this, R.string.profile_save_failed, Toast.LENGTH_LONG).show();
                    return;
                }
                data.refreshAccount();
                if (view() == form) show(Screen.PROFILE, Motion.BACK);
                else view().bind(data);
            });
            return;
        }
        app().accounts().rename(data.account().email, name);
        data.refreshAccount();
        show(Screen.PROFILE, Motion.BACK);
    }

    private void logOut() {
        app().session().end();
        if (BuildConfig.FIREBASE_ENABLED) OnlineAccount.clearCredentials(this);
        room.leaveSeats();
        openFrom(AccountActivity.class);
    }

    /** Titik GPS dan Bluetooth mengikuti keadaan perangkat tanpa meminta izin lokasi. */
    private void showDeviceStatus() {
        LocationManager location = getSystemService(LocationManager.class);
        showStatus(R.id.status_gps, location != null && location.isLocationEnabled(),
                R.string.gps_on, R.string.gps_off);
        BluetoothManager bluetooth = getSystemService(BluetoothManager.class);
        boolean on = bluetooth != null && bluetooth.getAdapter() != null
                && bluetooth.getAdapter().isEnabled();
        showStatus(R.id.status_bluetooth, on, R.string.bluetooth_on, R.string.bluetooth_off);
    }

    private void showStatus(@IdRes int id, boolean on, @StringRes int yes, @StringRes int no) {
        View dot = find(id);
        dot.setBackgroundTintList(on ? null
                : ColorStateList.valueOf(getColor(R.color.status_off)));
        dot.setContentDescription(getString(on ? yes : no));
    }

    // Membuat room

    private void openRoom(boolean asHost, Screen next) {
        room.open(asHost);
        afterSafety = next;
        data.agreed = false;
        show(data.account().agreed ? next : Screen.SAFETY, Motion.FORWARD);
    }

    private void showAgreement() {
        view().bind(data);
        find(R.id.btn_persetujuan).setSelected(data.agreed);
        find(R.id.btn_lanjut).setEnabled(data.agreed);
    }

    private void acceptSafety() {
        app().accounts().agree(data.account().email);
        data.refreshAccount();
        show(afterSafety, Motion.FORWARD);
    }

    private void bindModes() {
        bindMode(R.id.btn_classic, GameMode.CLASSIC);
        bindMode(R.id.btn_infection, GameMode.INFECTION);
        bindMode(R.id.btn_freeze_tag, GameMode.FREEZE_TAG);
        bindMode(R.id.btn_closing_net, GameMode.CLOSING_NET);
        bindMode(R.id.btn_battle_royale, GameMode.BATTLE_ROYALE);
        bindMode(R.id.btn_vip_escort, GameMode.VIP_ESCORT);
        bindMode(R.id.btn_blackout, GameMode.BLACKOUT);
        click(R.id.btn_shuffle_mode, () -> {
            room.shuffleMode();
            show(Screen.CONFIG, Motion.FORWARD);
        });
        click(R.id.btn_impostor, () -> launch(ImpostorActivity.class));
    }

    private void bindMode(@IdRes int id, GameMode mode) {
        click(id, () -> {
            room.choose(mode);
            show(Screen.CONFIG, Motion.FORWARD);
        });
    }

    private void bindRange(@IdRes int id, TagRange range) {
        click(id, () -> {
            room.tagRange = range;
            showRange();
        });
    }

    private void showRange() {
        view().bind(data);
        find(R.id.btn_0_3_m).setSelected(room.tagRange == TagRange.NEAR);
        find(R.id.btn_1_meter).setSelected(room.tagRange == TagRange.MID);
        find(R.id.btn_2_meter).setSelected(room.tagRange == TagRange.FAR);
    }

    private void showSwap() {
        view().bind(data);
        ViewCompat.setStateDescription(find(R.id.btn_tukar_peran), data.text("swapLabel"));
    }

    // Zona

    private void placeBoundary() {
        Zone.Circle circle = room.zone.circle(Zone.FULL);
        view().place(find(R.id.batas_zona), circle.x - circle.radius, circle.y - circle.radius,
                circle.radius * 2, circle.radius * 2);
    }

    private void bindZoneEditor() {
        bindRadius(R.id.btn_50_m, 50);
        bindRadius(R.id.btn_75_m, 75);
        bindRadius(R.id.btn_100_m, 100);
        click(R.id.btn_tinjau_zona, () -> show(Screen.ZONE, Motion.FORWARD));

        View map = new View(this);
        map.setFocusable(true);
        map.setContentDescription(getString(R.string.move_center));
        map.setOnTouchListener((target, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) target.performClick();
            moveCenter(view().toDesignX(target.getLeft() + event.getX()),
                    view().toDesignY(target.getTop() + event.getY()));
            return true;
        });
        map.setOnKeyListener((target, key, event) ->
                event.getAction() == KeyEvent.ACTION_DOWN && nudge(key));
        addNudge(map, R.string.move_north, KeyEvent.KEYCODE_DPAD_UP);
        addNudge(map, R.string.move_south, KeyEvent.KEYCODE_DPAD_DOWN);
        addNudge(map, R.string.move_west, KeyEvent.KEYCODE_DPAD_LEFT);
        addNudge(map, R.string.move_east, KeyEvent.KEYCODE_DPAD_RIGHT);
        view().addAt(map, view().indexOfChild(find(R.id.btn_kembali)), 9, 164, 372, 402);
        drawZone();
    }

    private void addNudge(View map, @StringRes int label, int key) {
        ViewCompat.addAccessibilityAction(map, getString(label), (target, args) -> nudge(key));
    }

    private boolean nudge(int key) {
        int x = room.zone.centerX(), y = room.zone.centerY();
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP:
                moveCenter(x, y - 6);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                moveCenter(x, y + 6);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                moveCenter(x - 6, y);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                moveCenter(x + 6, y);
                return true;
            default:
                return false;
        }
    }

    private void moveCenter(float x, float y) {
        room.zone.moveCenter(x, y);
        drawZone();
    }

    private void bindRadius(@IdRes int id, int meters) {
        click(id, () -> {
            room.zone.setMeters(meters);
            view().bind(data);
            drawZone();
        });
    }

    private void drawZone() {
        Zone zone = room.zone;
        placeBoundary();
        view().shiftAnchors(zone.centerX() - Zone.DEFAULT_CENTER_X,
                zone.centerY() - Zone.DEFAULT_CENTER_Y, 0, 0);
        int radius = zone.radius(Zone.FULL);
        view().setChildWidth(find(R.id.garis_radius), radius - 7);
        view().place(find(R.id.ujung_radius),
                zone.centerX() + radius - 5, zone.centerY() - 5, 10, 10);
        find(R.id.btn_50_m).setSelected(zone.meters() == 50);
        find(R.id.btn_75_m).setSelected(zone.meters() == 75);
        find(R.id.btn_100_m).setSelected(zone.meters() == 100);
    }

    // Gabung room

    private void bindCode() {
        EditText field = find(R.id.input_code);
        field.setText(room.code);
        field.setSelection(field.length());
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                String clean = text.toString().toUpperCase(Locale.ROOT)
                        .replaceAll("[^A-Z]", "");
                if (!clean.contentEquals(text)) {
                    text.replace(0, text.length(), clean);
                    return;
                }
                room.code = clean;
                showCode();
            }
        });
        field.setOnEditorActionListener((target, action, event) -> {
            submitCode();
            return true;
        });
        click(R.id.btn_gabung, this::submitCode);
        click(R.id.btn_pindai_qr, () -> show(Screen.SCAN, Motion.FORWARD));
        showCode();
    }

    private void showCode() {
        view().bind(data);
        find(R.id.btn_gabung).setEnabled(!data.flag("codeIncomplete"));
    }

    private void submitCode() {
        switch (RoomCode.check(room.code)) {
            case OK:
                enterRoom();
                break;
            case ROOM_FULL:
                rejectCode(R.string.error_code_full);
                break;
            case NOT_FOUND:
                rejectCode(R.string.error_code_missing);
                break;
            default:
                rejectCode(R.string.error_code_length);
                break;
        }
    }

    private void rejectCode(@StringRes int message) {
        FieldError.show(view(), find(R.id.input_code), message);
    }

    /** Room contoh milik Raka memakai Closing Net. */
    private void enterRoom() {
        room.code = RoomCode.OPEN;
        room.choose(GameMode.CLOSING_NET);
        show(Screen.GUEST, Motion.FORWARD);
    }

    // Ronde

    private void takeSeats() {
        room.takeSeats();
        view().bind(data);
    }

    private void startRound() {
        launch(MatchActivity.class);
    }

    private void launch(Class<? extends ScreenActivity> target) {
        rounds.launch(new Intent(this, target), ActivityOptionsCompat.makeCustomAnimation(
                this, android.R.anim.fade_in, android.R.anim.fade_out));
    }

    private void onRoundClosed(ActivityResult result) {
        if (data == null || data.account() == null) return;
        if (result.getResultCode() == RESULT_AGAIN) {
            room.swapStarter();
            show(room.host ? Screen.READY : Screen.GUEST, Motion.NONE);
        } else if (result.getResultCode() == RESULT_MODES) {
            show(Screen.MODES, Motion.NONE);
        } else {
            show(Screen.HOME, Motion.NONE);
        }
    }
}
