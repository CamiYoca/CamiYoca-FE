package com.camiyoca.app.account;

import android.os.Bundle;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.credentials.exceptions.GetCredentialCancellationException;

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
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;

/** Masuk, daftar, nama pemain, dan pemulihan kata sandi. */
public final class AccountActivity extends ScreenActivity {
    private static final int MIN_PASSWORD = 8;

    private final ScreenData data = new FormData();
    private boolean passwordShown;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (app().session().account() != null) {
            openFrom(RoomActivity.class);
            return;
        }
        show(Screen.WELCOME, Motion.NONE);
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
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
                click(R.id.btn_lanjut_dengan_google, this::chooseGoogle);
                click(R.id.btn_lupa_kata_sandi, () -> open(Screen.FORGOT, Motion.FORWARD));
                click(R.id.btn_masuk, this::login);
                click(R.id.btn_belum_punya_akun_daftar, () -> open(Screen.REGISTER, Motion.FORWARD));
                break;
            case REGISTER:
                bindForm(() -> open(Screen.WELCOME, Motion.BACK), this::register);
                click(R.id.btn_lanjut_dengan_google, this::chooseGoogle);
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
                open(Screen.LOGIN, Motion.BACK);
                return true;
            default:
                open(Screen.WELCOME, Motion.BACK);
                return true;
        }
    }

    /** Sandi selalu tertutup lagi setiap berpindah layar. */
    private void open(Screen next, Motion motion) {
        passwordShown = false;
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
        authenticate(FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password), false);
    }

    private void register() {
        if (busy) return;
        String email = validEmail();
        if (email == null) return;
        String password = validPassword();
        if (password == null) return;
        authenticate(FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password), false);
    }

    private void chooseGoogle() {
        if (!busy) authenticate(OnlineAccount.google(this), true);
    }

    private void authenticate(Task<AuthResult> request, boolean google) {
        busy = true;
        request.addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) return;
            if (!result.isSuccessful()) {
                busy = false;
                Exception error = result.getException();
                if (error instanceof GetCredentialCancellationException) return;
                if (!google && error instanceof FirebaseAuthInvalidCredentialsException && screen() == Screen.LOGIN) {
                    reject(R.id.input_password, R.string.error_login);
                    return;
                }
                if (error instanceof FirebaseAuthUserCollisionException) {
                    reject(R.id.input_email, R.string.error_registered);
                    return;
                }
                Toast.makeText(this, google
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

    private void leaveName() {
        app().session().end();
        OnlineAccount.clearCredentials(this);
        open(Screen.REGISTER, Motion.BACK);
    }

    private void finishRegistration(String name) {
        if (busy) return;
        syncProfile(name, false);
    }

    private void requestReset() {
        if (busy) return;
        String email = validEmail();
        if (email == null) return;
        busy = true;
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) return;
            busy = false;
            Toast.makeText(this, result.isSuccessful() ? R.string.reset_sent : R.string.reset_failed,
                    Toast.LENGTH_LONG).show();
            if (result.isSuccessful()) open(Screen.LOGIN, Motion.BACK);
        });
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
