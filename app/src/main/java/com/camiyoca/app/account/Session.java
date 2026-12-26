package com.camiyoca.app.account;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;

/** Akun yang sedang masuk. Tetap tersimpan setelah aplikasi ditutup. */
public final class Session {
    private static final String KEY_LAST = "last_email";
    private static final String KEY_ACTIVE = "active_email";

    private final SharedPreferences prefs;
    private final AccountStore accounts;
    private String verifiedEmail;

    public Session(Context context, AccountStore accounts) {
        prefs = context.getSharedPreferences("firebase", Context.MODE_PRIVATE);
        this.accounts = accounts;
        String stored = prefs.getString(KEY_ACTIVE, "");
        if (!stored.isEmpty()) verifiedEmail = AccountStore.normalize(stored);
    }

    public void start(String email) {
        verifiedEmail = AccountStore.normalize(email);
        prefs.edit()
                .putString(KEY_LAST, verifiedEmail)
                .putString(KEY_ACTIVE, verifiedEmail)
                .apply();
    }

    public void end() {
        verifiedEmail = null;
        prefs.edit().remove(KEY_ACTIVE).apply();
        FirebaseAuth.getInstance().signOut();
    }

    /** null bila belum ada yang masuk. */
    public Account account() {
        var user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) return null;
        String email = AccountStore.normalize(user.getEmail());
        if (verifiedEmail != null && !verifiedEmail.equalsIgnoreCase(email)) return null;
        Account found = accounts.find(email);
        if (found != null) verifiedEmail = email;
        return found;
    }

    /** Email terakhir, untuk mengisi kolom di layar Masuk. */
    public String lastEmail() {
        return prefs.getString(KEY_LAST, "");
    }
}
