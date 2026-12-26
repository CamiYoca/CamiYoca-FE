package com.camiyoca.app.account;

import android.content.Intent;
import android.os.Bundle;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException;
import androidx.credentials.exceptions.GetCredentialUnsupportedException;
import androidx.credentials.exceptions.NoCredentialException;

import com.camiyoca.app.R;
import com.camiyoca.app.room.RoomActivity;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.FieldError;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseNetworkException;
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
        // Peluncur bisa membuka ikon lagi saat lobi atau ronde masih di tumpukan.
        Intent intent = getIntent();
        if (!isTaskRoot() && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            finish();
            return;
        }
        if (app().session().account() != null) {
            openFrom(RoomActivity.class);
            return;
        }
        show(Screen.WELCOME, Motion.NONE);
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            syncProfile(null, true);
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
                if (error instanceof NoCredentialException) {
                    Toast.makeText(this, R.string.google_no_account, Toast.LENGTH_LONG).show();
                    return;
                }
                if (error instanceof GetCredentialProviderConfigurationException
                        || error instanceof GetCredentialUnsupportedException) {
                    Toast.makeText(this, R.string.google_unavailable, Toast.LENGTH_LONG).show();
                    return;
                }
                if (error instanceof FirebaseNetworkException) {
                    Toast.makeText(this, R.string.network_error, Toast.LENGTH_LONG).show();
                    return;
                }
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
            var user = result.getResult().getUser();
            var info = result.getResult().getAdditionalUserInfo();
            String initialName = (info != null && info.isNewUser()) ? defaultName(user) : null;
            syncProfile(initialName, false);
        });
    }

    private void syncProfile(String initialName, boolean autoResume) {
        busy = true;
        OnlineAccount.sync(app(), null).addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) return;
            if (!result.isSuccessful()) {
                busy = false;
                if (isAuthRejected(result.getException())) {
                    app().session().end();
                }
                Toast.makeText(this, R.string.profile_failed, Toast.LENGTH_LONG).show();
                return;
            }
            String email = result.getResult();
            Account saved = app().accounts().find(email);
            if (initialName != null && saved != null
                    && getString(R.string.default_name).equals(saved.name)) {
                OnlineAccount.sync(app(), initialName).addOnCompleteListener(renamed -> {
                    if (isFinishing() || isDestroyed()) return;
                    busy = false;
                    app().session().start(renamed.isSuccessful() ? renamed.getResult() : email);
                    openFrom(RoomActivity.class);
                });
                return;
            }
            busy = false;
            app().session().start(email);
            openFrom(RoomActivity.class);
        });
    }

    private static boolean isAuthRejected(Throwable error) {
        Throwable cursor = error;
        for (int depth = 0; cursor != null && depth < 6; depth++) {
            if (cursor instanceof OnlineAccount.ApiException) {
                return ((OnlineAccount.ApiException) cursor).status == 401;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private static String defaultName(com.google.firebase.auth.FirebaseUser user) {
        if (user == null) return null;
        String display = user.getDisplayName();
        if (display != null && !display.trim().isEmpty()) {
            String first = display.trim().split("\\s+")[0].replaceAll("[\\p{Cc}\\p{Cf}]", "");
            if (!first.isEmpty()) return first.length() > 10 ? first.substring(0, 10) : first;
        }
        String email = user.getEmail();
        if (email != null) {
            int at = email.indexOf('@');
            String local = (at > 0 ? email.substring(0, at) : email).trim();
            String token = local.split("[._+-]+")[0].replaceAll("[\\p{Cc}\\p{Cf}]", "");
            if (!token.isEmpty()) {
                String clean = token.length() > 10 ? token.substring(0, 10) : token;
                return Character.toUpperCase(clean.charAt(0)) + clean.substring(1);
            }
        }
        return null;
    }

    private void leaveName() {
        app().session().end();
        OnlineAccount.clearCredentials(this);
        open(Screen.REGISTER, Motion.BACK);
    }

    private void finishRegistration(String name) {
        if (busy) return;
        busy = true;
        OnlineAccount.sync(app(), name).addOnCompleteListener(result -> {
            if (isFinishing() || isDestroyed()) return;
            busy = false;
            if (!result.isSuccessful()) {
                Toast.makeText(this, R.string.profile_save_failed, Toast.LENGTH_LONG).show();
                return;
            }
            app().session().start(result.getResult());
            openFrom(RoomActivity.class);
        });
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
