package com.camiyoca.app.account;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.camiyoca.app.BuildConfig;
import com.camiyoca.app.R;

import java.util.Locale;

/** Akun demo dan cache profil Firebase disimpan di dua basis data terpisah. */
public final class AccountStore extends SQLiteOpenHelper {
    private static final String TABLE = "accounts";

    private final Context context;

    public AccountStore(Context context) {
        super(context, BuildConfig.FIREBASE_ENABLED ? "profiles.db" : "camiyoca.db", null, 1);
        this.context = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "email TEXT PRIMARY KEY,"
                + "name TEXT NOT NULL,"
                + "salt BLOB,"
                + "hash BLOB,"
                + "played INTEGER NOT NULL DEFAULT 0,"
                + "won INTEGER NOT NULL DEFAULT 0,"
                + "tags INTEGER NOT NULL DEFAULT 0,"
                + "agreed INTEGER NOT NULL DEFAULT 0)");
        if (!BuildConfig.FIREBASE_ENABLED) seedDemo(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Versi 1 adalah skema pertama.
    }

    /** Akun contoh dari desain supaya aplikasi bisa langsung dicoba. */
    private void seedDemo(SQLiteDatabase db) {
        ContentValues demo = row(context.getString(R.string.demo_email), context.getString(R.string.demo_name));
        putPassword(demo, context.getString(R.string.demo_password));
        demo.put("played", 8);
        demo.put("won", 5);
        demo.put("tags", 12);
        db.insertOrThrow(TABLE, null, demo);
        db.insertOrThrow(TABLE, null,
                row(context.getString(R.string.demo_email_2), context.getString(R.string.demo_name_2)));
    }

    public Account find(String email) {
        try (Cursor c = getReadableDatabase().query(TABLE,
                new String[]{"email", "name", "played", "won", "tags", "agreed"},
                "email = ?", new String[]{normalize(email)}, null, null, null)) {
            if (!c.moveToFirst()) return null;
            return new Account(c.getString(0), c.getString(1),
                    c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5) == 1);
        }
    }

    public boolean passwordMatches(String email, String password) {
        try (Cursor c = getReadableDatabase().query(TABLE, new String[]{"salt", "hash"},
                "email = ? AND hash IS NOT NULL", new String[]{normalize(email)}, null, null, null)) {
            return c.moveToFirst() && PasswordHasher.matches(password, c.getBlob(0), c.getBlob(1));
        }
    }

    public void create(String email, String password, String name) {
        ContentValues values = row(email, name);
        putPassword(values, password);
        getWritableDatabase().insertOrThrow(TABLE, null, values);
    }

    public void setPassword(String email, String password) {
        ContentValues values = new ContentValues();
        putPassword(values, password);
        update(email, values);
    }

    public void rename(String email, String name) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        update(email, values);
    }

    public void agree(String email) {
        ContentValues values = new ContentValues();
        values.put("agreed", 1);
        update(email, values);
    }

    public void addRound(String email, boolean won, int tags) {
        if (BuildConfig.FIREBASE_ENABLED) return; // Ronde simulasi tidak memberi poin server.
        getWritableDatabase().execSQL("UPDATE " + TABLE
                        + " SET played = played + 1, won = won + ?, tags = tags + ? WHERE email = ?",
                new Object[]{won ? 1 : 0, tags, normalize(email)});
    }

    void saveProfile(Account account) {
        ContentValues values = row(account.email, account.name);
        values.put("played", account.played);
        values.put("won", account.won);
        values.put("tags", account.tags);
        SQLiteDatabase db = getWritableDatabase();
        if (db.update(TABLE, values, "email = ?", new String[]{normalize(account.email)}) == 0) {
            db.insertOrThrow(TABLE, null, values);
        }
    }

    private void update(String email, ContentValues values) {
        getWritableDatabase().update(TABLE, values, "email = ?", new String[]{normalize(email)});
    }

    private static ContentValues row(String email, String name) {
        ContentValues values = new ContentValues();
        values.put("email", normalize(email));
        values.put("name", name);
        return values;
    }

    private static void putPassword(ContentValues values, String password) {
        byte[] salt = PasswordHasher.newSalt();
        values.put("salt", salt);
        values.put("hash", PasswordHasher.hash(password, salt));
    }

    static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
