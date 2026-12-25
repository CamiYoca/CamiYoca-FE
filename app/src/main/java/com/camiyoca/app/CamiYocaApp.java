package com.camiyoca.app;

import android.app.Application;

import com.camiyoca.app.account.AccountStore;
import com.camiyoca.app.account.Session;
import com.camiyoca.app.game.Room;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Menyimpan data yang dipakai bersama oleh semua activity. */
public final class CamiYocaApp extends Application {
    private final Executor background = Executors.newSingleThreadExecutor();
    private final Room room = new Room();
    private AccountStore accounts;
    private Session session;

    @Override
    public void onCreate() {
        super.onCreate();
        accounts = new AccountStore(this);
        session = new Session(this, accounts);
        background.execute(accounts::getWritableDatabase);
    }

    public AccountStore accounts() {
        return accounts;
    }

    public Session session() {
        return session;
    }

    public Room room() {
        return room;
    }

    /** Hash kata sandi sengaja lambat, jadi tidak boleh berjalan di utas utama. */
    public Executor background() {
        return background;
    }
}
