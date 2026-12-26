package com.camiyoca.app.account;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.Locale;

/** Cache profil yang berhasil dimuat dari API. */
public final class AccountStore extends SQLiteOpenHelper {
    private static final String TABLE = "accounts";

    public AccountStore(Context context) {
        super(context, "profiles.db", null, 2);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "email TEXT PRIMARY KEY,"
                + "name TEXT NOT NULL,"
                + "id TEXT NOT NULL,"
                + "played INTEGER NOT NULL DEFAULT 0,"
                + "won INTEGER NOT NULL DEFAULT 0,"
                + "tags INTEGER NOT NULL DEFAULT 0,"
                + "agreed INTEGER NOT NULL DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE accounts ADD COLUMN id TEXT");
    }

    public Account find(String email) {
        try (Cursor c = getReadableDatabase().query(TABLE,
                new String[]{"email", "name", "played", "won", "tags", "agreed", "id"},
                "email = ? AND length(id) > 0", new String[]{normalize(email)}, null, null, null)) {
            if (!c.moveToFirst()) return null;
            return new Account(c.getString(6), c.getString(0), c.getString(1),
                    c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5) == 1);
        }
    }

    public void agree(String email) {
        ContentValues values = new ContentValues();
        values.put("agreed", 1);
        update(email, values);
    }

    void saveProfile(Account account) {
        ContentValues values = new ContentValues();
        values.put("id", account.id);
        values.put("name", account.name);
        values.put("email", normalize(account.email));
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

    static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
