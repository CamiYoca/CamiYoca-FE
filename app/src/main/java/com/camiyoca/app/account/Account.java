package com.camiyoca.app.account;

/** Data satu akun pemain. */
public final class Account {
    public final String id;
    public final String email;
    public final String name;
    public final int played;
    public final int won;
    public final int tags;
    /** Persetujuan aturan aman cukup diberikan sekali. */
    public final boolean agreed;

    Account(String id, String email, String name, int played, int won, int tags, boolean agreed) {
        this.id = id;
        this.email = email;
        this.name = name;
        this.played = played;
        this.won = won;
        this.tags = tags;
        this.agreed = agreed;
    }
}
