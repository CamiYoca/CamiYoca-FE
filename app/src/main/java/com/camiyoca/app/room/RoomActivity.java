package com.camiyoca.app.room;

import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.location.LocationManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IdRes;
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;

import com.camiyoca.app.R;
import com.camiyoca.app.account.AccountActivity;
import com.camiyoca.app.account.NameForm;
import com.camiyoca.app.account.OnlineAccount;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.RoomCode;
import com.camiyoca.app.game.TagRange;
import com.camiyoca.app.live.LiveActivity;
import com.camiyoca.app.mission.Mission;
import com.camiyoca.app.mission.MissionType;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.FieldError;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.util.Locale;

/** Beranda, profil, pengaturan room, aturan Impostor, dan latihan misi. */
public final class RoomActivity extends ScreenActivity {
    private static final int[] TRAINING_BUTTONS = {
            R.id.btn_sambungkan_sinyal, R.id.btn_kunci_frekuensi, R.id.btn_sambungkan_kabel,
            R.id.btn_ingat_urutan, R.id.btn_kalibrasi_radar, R.id.btn_susun_fragmen,
            R.id.btn_tangkap_ikan, R.id.btn_buka_brankas, R.id.btn_cari_yang_berbeda,
            R.id.btn_urutkan_gelembung};

    private RoomData data;
    private Room room;
    private boolean renaming;
    private MissionType training = MissionType.SIGNAL;
    /** Tujuan setelah pemain menyetujui aturan aman. */
    private Screen afterSafety = Screen.MODES;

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
        OnlineAccount.sync(app(), null).addOnSuccessListener(this, ignored -> {
            if (isDestroyed() || isFinishing()) return;
            data.refreshAccount();
            if (data.account() != null && view() != null) view().bind(data);
        });
        if (LiveActivity.hasSession(this, data.account().id)) openLive(false, true);
    }

    @Override
    protected DesignLayout createView(Screen next) {
        DesignLayout view = super.createView(next);
        if (next == Screen.TRAINING_MISSION) addBoard(training.layout, view);
        return view;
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
                click(R.id.btn_atur_zona, () -> openLive(false));
                showRange();
                showSwap();
                break;
            case JOIN:
                room.leaveSeats();
                bindCode();
                break;
            case IMP_RULES:
                room.leaveSeats();
                click(R.id.btn_buka_lobi, () -> {
                    room.code = "";
                    openLive(true);
                });
                click(R.id.btn_latihan_misi, () -> show(Screen.TRAINING, Motion.FORWARD));
                break;
            case TRAINING:
                bindTraining();
                break;
            case TRAINING_MISSION:
                training.create().attach(view, new Mission.Host() {
                    @Override
                    public void later(long delayMs, Runnable action) {
                        RoomActivity.this.later(delayMs, action);
                    }

                    @Override
                    public void onMissionSolved() {
                        show(Screen.MISSION_SUCCESS, Motion.REVEAL);
                    }
                });
                break;
            case MISSION_SUCCESS:
                click(R.id.btn_pilih_misi_lain, () -> show(Screen.TRAINING, Motion.BACK));
                break;
            default:
                throw new IllegalStateException("Bukan layar room: " + screen);
        }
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
            case IMP_RULES:
                show(Screen.MODES, Motion.BACK);
                return true;
            case TRAINING:
                show(Screen.IMP_RULES, Motion.BACK);
                return true;
            case TRAINING_MISSION:
            case MISSION_SUCCESS:
                show(Screen.TRAINING, Motion.BACK);
                return true;
            default:
                show(Screen.HOME, Motion.BACK);
                return true;
        }
    }

    // Profil

    private void rename(String name) {
        if (renaming) return;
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
    }

    private void logOut() {
        app().session().end();
        OnlineAccount.clearCredentials(this);
        room.leaveSeats();
        openFrom(AccountActivity.class);
    }

    /** Titik GPS dan internet mengikuti keadaan perangkat tanpa meminta izin lokasi. */
    private void showDeviceStatus() {
        LocationManager location = getSystemService(LocationManager.class);
        showStatus(R.id.status_gps, location != null && location.isLocationEnabled(),
                R.string.gps_on, R.string.gps_off);
        ConnectivityManager network = getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = network.getNetworkCapabilities(network.getActiveNetwork());
        showStatus(R.id.status_network, caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                R.string.network_on, R.string.network_off);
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
        click(R.id.btn_impostor, () -> show(Screen.IMP_RULES, Motion.FORWARD));
    }

    private void bindTraining() {
        for (int i = 0; i < TRAINING_BUTTONS.length; i++) {
            MissionType type = MissionType.values()[i];
            click(TRAINING_BUTTONS[i], () -> {
                training = type;
                show(Screen.TRAINING_MISSION, Motion.FORWARD);
            });
        }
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
        click(R.id.btn_pindai_qr, this::scan);
        showCode();
    }

    private void showCode() {
        view().bind(data);
        find(R.id.btn_gabung).setEnabled(!data.flag("codeIncomplete"));
    }

    private void scan() {
        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build();
        GmsBarcodeScanning.getClient(this, options).startScan()
                .addOnSuccessListener(this, barcode -> {
                    String code = RoomCode.parse(barcode.getRawValue());
                    if (code == null) {
                        Toast.makeText(this, "QR ini tidak berisi kode room CamiYoca.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    ((EditText) find(R.id.input_code)).setText(code);
                    submitCode();
                }).addOnFailureListener(this, error ->
                        Toast.makeText(this, "Pemindai tidak tersedia. Ketik kode dari host.", Toast.LENGTH_LONG).show());
    }

    private void submitCode() {
        if (RoomCode.parse(room.code) == null) {
            FieldError.show(view(), find(R.id.input_code), R.string.error_code_length);
            return;
        }
        openLive(false);
    }

    private final androidx.activity.result.ActivityResultLauncher<Intent> live =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK) return;
                show(Screen.HOME, Motion.NONE);
                OnlineAccount.sync(app(), null).addOnSuccessListener(this, ignored -> {
                    data.refreshAccount();
                    if (data.account() != null) view().bind(data);
                });
            });

    private void openLive(boolean impostor) {
        openLive(impostor, false);
    }

    private void openLive(boolean impostor, boolean restore) {
        live.launch(new Intent(this, LiveActivity.class)
                .putExtra("code", room.host ? "" : room.code)
                .putExtra("impostor", impostor)
                .putExtra("restore", restore));
    }
}
