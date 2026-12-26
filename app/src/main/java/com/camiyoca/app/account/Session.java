package com.camiyoca.app.account;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;

/** Akun yang sedang masuk. Tetap tersimpan setelah aplikasi ditutup. */
public final class Session {
    private static final String KEY_LAST = "last_email";

    private final SharedPreferences prefs;
    private final AccountStore accounts;
    private String verifiedEmail;

    public Session(Context context, AccountStore accounts) {
        prefs = context.getSharedPreferences("firebase", Context.MODE_PRIVATE);
        this.accounts = accounts;
    }

    public void start(String email) {
        verifiedEmail = AccountStore.normalize(email);
        prefs.edit().putString(KEY_LAST, verifiedEmail).apply();
    }

    public void end() {
        verifiedEmail = null;
        FirebaseAuth.getInstance().signOut();
    }

    /** null bila belum ada yang masuk. */
    public Account account() {
        var user = FirebaseAuth.getInstance().getCurrentUser();
        if (verifiedEmail == null || user == null || !verifiedEmail.equalsIgnoreCase(user.getEmail())) return null;
        return accounts.find(verifiedEmail);
    }

    /** Email terakhir, untuk mengisi kolom di layar Masuk. */
    public String lastEmail() {
        return prefs.getString(KEY_LAST, "");
    }
}
