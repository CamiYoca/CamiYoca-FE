package com.camiyoca.app.account;

import android.content.Context;
import android.content.SharedPreferences;

/** Akun yang sedang masuk. Tetap tersimpan setelah aplikasi ditutup. */
public final class Session {
    private static final String KEY_EMAIL = "email";
    private static final String KEY_LAST = "last_email";

    private final SharedPreferences prefs;
    private final AccountStore accounts;

    public Session(Context context, AccountStore accounts) {
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE);
        this.accounts = accounts;
    }

    public void start(String email) {
        String key = AccountStore.normalize(email);
        prefs.edit().putString(KEY_EMAIL, key).putString(KEY_LAST, key).apply();
    }

    public void end() {
        prefs.edit().remove(KEY_EMAIL).apply();
    }

    /** null bila belum ada yang masuk. */
    public Account account() {
        String email = prefs.getString(KEY_EMAIL, null);
        return email == null ? null : accounts.find(email);
    }

    /** Email terakhir, untuk mengisi kolom di layar Masuk. */
    public String lastEmail() {
        return prefs.getString(KEY_LAST, "");
    }
}
