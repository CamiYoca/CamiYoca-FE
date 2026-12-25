package com.camiyoca.app.ui;

/** Layar yang ditinggalkan sementara. Menyimpan sisa waktunya sampai pemain kembali. */
public final class Held {
    public final Screen screen;
    private final long deadline;
    private final long left;

    public Held(Screen screen, long deadline, long now) {
        this.screen = screen;
        this.deadline = deadline;
        this.left = deadline == 0 ? 0 : Math.max(1, deadline - now);
    }

    /** Tenggat baru saat pemain kembali, atau 0 bila layar tidak memakai waktu. */
    public long deadlineAt(long now) {
        if (deadline == 0) return 0;
        return screen.keepsRunning() ? deadline : now + left;
    }

    public boolean expired(long now) {
        return deadline != 0 && screen.keepsRunning() && now >= deadline;
    }
}
