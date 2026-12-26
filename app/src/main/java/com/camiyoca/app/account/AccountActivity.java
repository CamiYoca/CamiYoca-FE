package com.camiyoca.app.account;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;

import com.camiyoca.app.BuildConfig;
import com.camiyoca.app.R;
import com.camiyoca.app.room.RoomActivity;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.FieldError;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Masuk, daftar, nama pemain, dan pemulihan kata sandi. */
public final class AccountActivity extends ScreenActivity {
    private static final int MIN_PASSWORD = 8;

    private final ScreenData data = new FormData();
    private boolean passwordShown, confirmShown;
    /** Akun baru disimpan setelah nama pemain diisi. */
    private String newEmail, newPassword;
    private String resetEmail;
    /** Sandi sedang di-hash. Sentuhan dan tombol kembali ditahan sampai selesai. */
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (app().session().account() != null) {
            openFrom(RoomActivity.class);
            return;
        }
        show(Screen.WELCOME, Motion.NONE);
        if (BuildConfig.FIREBASE_ENABLED && FirebaseAuth.getInstance().getCurrentUser() != null) {
            syncProfile(null, false);
        }
    }

    @Override
    protected ScreenData data() {
        return data;
    }

    @Override
    protected void onShow(Screen screen, DesignLayout view, boolean resumed) {
        if (!resumed) busy = false;
        switch (screen) {
            case WELCOME:
                click(R.id.btn_masuk, () -> open(Screen.LOGIN, Motion.FORWARD));
                click(R.id.btn_buat_akun, () -> open(Screen.REGISTER, Motion.FORWARD));
                break;
            case LOGIN:
                bindForm(() -> open(Screen.WELCOME, Motion.BACK), this::login);
                this.<EditText>find(R.id.input_email).setText(app().session().lastEmail());
                click(R.id.btn_lanjut_dengan_google, () -> chooseGoogle(false));
                click(R.id.btn_lupa_kata_sandi, () -> open(Screen.FORGOT, Motion.FORWARD));
                click(R.id.btn_masuk, this::login);
                click(R.id.btn_belum_punya_akun_daftar, () -> open(Screen.REGISTER, Motion.FORWARD));
                break;
            case REGISTER:
                bindForm(() -> open(Screen.WELCOME, Motion.BACK), this::register);
                click(R.id.btn_lanjut_dengan_google, () -> chooseGoogle(true));
                click(R.id.btn_daftar, this::register);
                click(R.id.btn_sudah_punya_akun_masuk, () -> open(Screen.LOGIN, Motion.BACK));
                break;
            case PLAYER:
                Account account = app().session().account();
                NameForm.bind(view, account == null ? "" : account.name, this::finishRegistration);
                click(R.id.btn_kembali, this::leaveName);
                click(R.id.btn_nanti_saja, () -> finishRegistration(getString(R.string.default_name)));
                break;
            case FORGOT:
                click(R.id.btn_kembali, () -> open(Screen.LOGIN, Motion.BACK));
                click(R.id.btn_kirim_tautan_pemulihan, this::requestReset);
                onDone(R.id.input_email, this::requestReset);
                break;
            case RESET:
                bindForm(() -> open(Screen.FORGOT, Motion.BACK), this::saveNewPassword);
                click(R.id.btn_tampilkan_konfirmasi_sandi, () -> {
                    confirmShown = !confirmShown;
                    reveal(R.id.input_password_confirm, confirmShown);
                });
                reveal(R.id.input_password_confirm, confirmShown);
                onDone(R.id.input_password_confirm, this::saveNewPassword);
                click(R.id.btn_simpan_sandi, this::saveNewPassword);
                break;
            case SUCCESS:
                click(R.id.btn_kembali_ke_masuk, () -> open(Screen.LOGIN, Motion.FORWARD));
                break;
            default:
                throw new IllegalStateException("Bukan layar akun: " + screen);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return busy || super.dispatchTouchEvent(event);
    }

    @Override
    protected boolean onBack(Screen screen) {
        if (busy) return true;
        switch (screen) {
            case WELCOME:
                return false;
            case PLAYER:
                leaveName();
                return true;
            case FORGOT:
            case SUCCESS:
                open(Screen.LOGIN, Motion.BACK);
                return true;
            case RESET:
                open(Screen.FORGOT, Motion.BACK);
                return true;
            default:
                open(Screen.WELCOME, Motion.BACK);
                return true;
        }
    }

    /** Sandi selalu tertutup lagi setiap berpindah layar. */
    private void open(Screen next, Motion motion) {
        passwordShown = false;
        confirmShown = false;
        show(next, motion);
    }

    private void bindForm(Runnable back, Runnable submit) {
        click(R.id.btn_kembali, back);
        click(R.id.btn_tampilkan_sandi, () -> {
            passwordShown = !passwordShown;
            reveal(R.id.input_password, passwordShown);
        });
        reveal(R.id.input_password, passwordShown);
        onDone(R.id.input_password, submit);
    }

    private void reveal(@IdRes int id, boolean shown) {
        EditText field = find(id);
        int cursor = field.getSelectionEnd();
        field.setTransformationMethod(shown ? null : PasswordTransformationMethod.getInstance());
        field.setSelection(Math.max(0, cursor));
        view().bind(data);
    }

    private void onDone(@IdRes int id, Runnable submit) {
        this.<EditText>find(id).setOnEditorActionListener((field, action, event) -> {
            submit.run();
            return true;
        });
    }

    private void login() {
        if (busy) return;
        String email = validEmail();
        if (email == null) return;
        String password = textOf(R.id.input_password);
        if (password.isEmpty()) {
            reject(R.id.input_password, R.string.error_password);
            return;
        }
        if (BuildConfig.FIREBASE_ENABLED) {
            authenticate(FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password));
            return;
        }
        hash(R.id.btn_masuk, () -> app().accounts().passwordMatches(email, password), ok -> {
            if (ok) enterHome(email);
            else reject(R.id.input_password, R.string.error_login);
        });
    }

    private void register() {
        if (busy) return;
        String email = validEmail();
        if (email == null) return;
        if (!BuildConfig.FIREBASE_ENABLED && app().accounts().find(email) != null) {
            reject(R.id.input_email, R.string.error_registered);
            return;
        }
        String password = validPassword();
        if (password == null) return;
        if (BuildConfig.FIREBASE_ENABLED) {
            authenticate(FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password));
            return;
        }
        newEmail = email;
        newPassword = password;
        open(Screen.PLAYER, Motion.FORWARD);
    }

    private void chooseGoogle(boolean firstTime) {
        if (busy) return;
        if (BuildConfig.FIREBASE_ENABLED) {
            authenticate(OnlineAccount.google(this));
            return;
        }
        DesignLayout sheet = openSheet(R.layout.sheet_google);
        click(sheet, R.id.btn_akun_andrian, () -> useGoogle(getString(R.string.demo_email), firstTime));
        click(sheet, R.id.btn_akun_kezia, () -> useGoogle(getString(R.string.demo_email_2), firstTime));
        click(sheet, R.id.btn_batal, this::closeSheet);
    }

    private void authenticate(Task<AuthResult> request) {
        busy = true;
        request.addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) return;
            if (!result.isSuccessful()) {
                busy = false;
                Exception error = result.getException();
                if (error instanceof GetCredentialCancellationException) return;
                if (error instanceof FirebaseAuthUserCollisionException) {
                    reject(R.id.input_email, R.string.error_registered);
                    return;
                }
                Toast.makeText(this, error instanceof GetCredentialException
                        ? R.string.google_failed : R.string.auth_failed, Toast.LENGTH_LONG).show();
                return;
            }
            var info = result.getResult().getAdditionalUserInfo();
            syncProfile(null, info != null && info.isNewUser());
        });
    }

    private void syncProfile(String name, boolean chooseName) {
        busy = true;
        OnlineAccount.sync(app(), name).addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) return;
            busy = false;
            if (!result.isSuccessful()) {
                if (name == null) app().session().end();
                Toast.makeText(this, name == null ? R.string.profile_failed : R.string.profile_save_failed,
                        Toast.LENGTH_LONG).show();
                return;
            }
            app().session().start(result.getResult());
            if (chooseName) open(Screen.PLAYER, Motion.FADE);
            else openFrom(RoomActivity.class);
        });
    }

    private void useGoogle(String email, boolean firstTime) {
        newEmail = null;
        newPassword = null;
        app().session().start(email);
        if (firstTime) open(Screen.PLAYER, Motion.FADE);
        else openFrom(RoomActivity.class);
    }

    private void leaveName() {
        app().session().end();
        if (BuildConfig.FIREBASE_ENABLED) OnlineAccount.clearCredentials(this);
        open(Screen.REGISTER, Motion.BACK);
    }

    private void finishRegistration(String name) {
        if (busy) return;
        if (BuildConfig.FIREBASE_ENABLED) {
            syncProfile(name, false);
            return;
        }
        if (newEmail == null) {
            Account account = app().session().account();
            app().accounts().rename(account.email, name);
            openFrom(RoomActivity.class);
            return;
        }
        String email = newEmail, password = newPassword;
        newEmail = null;
        newPassword = null;
        hash(R.id.btn_simpan, () -> {
            app().accounts().create(email, password, name);
            return email;
        }, this::enterHome);
    }

    private void requestReset() {
        if (busy) return;
        String email = validEmail();
        if (email == null) return;
        if (BuildConfig.FIREBASE_ENABLED) {
            busy = true;
            FirebaseAuth.getInstance().sendPasswordResetEmail(email).addOnCompleteListener(result -> {
                if (isFinishing() || isDestroyed()) return;
                busy = false;
                Toast.makeText(this, result.isSuccessful() ? R.string.reset_sent : R.string.reset_failed,
                        Toast.LENGTH_LONG).show();
                if (result.isSuccessful()) open(Screen.LOGIN, Motion.BACK);
            });
            return;
        }
        if (app().accounts().find(email) == null) {
            reject(R.id.input_email, R.string.error_unknown_email);
            return;
        }
        resetEmail = email;
        open(Screen.RESET, Motion.FORWARD);
    }

    private void saveNewPassword() {
        String password = validPassword();
        if (password == null) return;
        if (!password.equals(textOf(R.id.input_password_confirm))) {
            reject(R.id.input_password_confirm, R.string.error_confirm);
            return;
        }
        String email = resetEmail;
        hash(R.id.btn_simpan_sandi, () -> {
            app().accounts().setPassword(email, password);
            return email;
        }, saved -> open(Screen.SUCCESS, Motion.REVEAL));
    }

    /** Hash sandi butuh 1 sampai 3 detik, jadi tombolnya diberi putaran. */
    private <T> void hash(@IdRes int button, Supplier<T> work, Consumer<T> then) {
        if (busy) return;
        busy = true;
        View target = find(button);
        ProgressBar spinner = new ProgressBar(target.getContext());
        spinner.setIndeterminateTintList(ColorStateList.valueOf(getColor(R.color.surface)));
        spinner.setContentDescription(getString(R.string.processing));
        view().addAt(spinner, -1, view().leftOf(target) + view().widthOf(target) - 46,
                view().bottomOf(target) - 44, 26, 26);
        inBackground(work, result -> {
            busy = false;
            view().removeView(spinner);
            then.accept(result);
        });
    }

    private void enterHome(String email) {
        app().session().start(email);
        openFrom(RoomActivity.class);
    }

    private String validEmail() {
        String email = textOf(R.id.input_email).trim();
        if (Patterns.EMAIL_ADDRESS.matcher(email).matches()) return email;
        reject(R.id.input_email, R.string.error_email);
        return null;
    }

    private String validPassword() {
        String password = textOf(R.id.input_password);
        if (password.length() >= MIN_PASSWORD) return password;
        reject(R.id.input_password, R.string.error_password);
        return null;
    }

    private String textOf(@IdRes int id) {
        return this.<EditText>find(id).getText().toString();
    }

    private void reject(@IdRes int id, int message) {
        FieldError.show(view(), find(id), message);
    }

    /** Layar akun hanya memerlukan syarat tampil untuk tombol lihat sandi. */
    private final class FormData implements ScreenData {
        @Override
        public CharSequence text(String key) {
            throw new IllegalArgumentException("Teks tidak dikenal: " + key);
        }

        @Override
        public boolean flag(String key) {
            switch (key) {
                case "passwordShown":
                    return passwordShown;
                case "passwordHidden":
                    return !passwordShown;
                case "confirmShown":
                    return confirmShown;
                case "confirmHidden":
                    return !confirmShown;
                default:
                    throw new IllegalArgumentException("Syarat tidak dikenal: " + key);
            }
        }

        @Override
        public int avatarOf(int player) {
            return player;
        }
    }
}
