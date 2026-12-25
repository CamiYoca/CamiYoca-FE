package com.camiyoca.app.impostor;

import com.camiyoca.app.game.Clock;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.ui.Screen;

import java.util.List;
import java.util.Random;

/** Aturan satu ronde Impostor: waktu, kunci tag, misi, rapat, dan hasil. */
public final class ImpostorGame {
    public static final int TAGS_TO_WIN = 3;
    public static final int TOTAL_MISSIONS = 25;
    public static final long TAG_HOLD_MS = 2_000;

    static final long ROUND_MS = 600_000;
    static final long FIRST_LOCK_MS = 120_000;
    static final long TAG_LOCK_MS = 45_000;
    private static final long WITNESS_MS = 6_000;
    /** Rapat pertama terjadi setelah dua menit ronde berjalan. */
    private static final long FIRST_REPORT_MS = 120_000;
    /** Kru lain menyelesaikan satu misi tiap 18 detik bila pemain ini Impostor. */
    private static final int SECONDS_PER_MISSION = 18;

    private final Player role;
    private final List<Integer> deck;
    private final boolean suspectNamedLast;

    private long endsAt;
    private long tagReadyAt;
    /** Saat Impostor menyerang Kru ini, 0 bila belum ada ancaman. */
    private long attackAt;
    private int done;
    private int tasks;
    private int tags;
    private boolean alive = true;
    private boolean arrived;
    private boolean reported;
    private boolean timedOut;
    private boolean closed;
    private Player voted;

    public ImpostorGame(Player role, List<Integer> deck, boolean suspectNamedLast) {
        this.role = role;
        this.deck = deck;
        this.suspectNamedLast = suspectNamedLast;
    }

    public static ImpostorGame draw(Random random) {
        return new ImpostorGame(Player.values()[random.nextInt(Player.values().length)],
                MissionDealer.deal(random).get(0), random.nextBoolean());
    }

    /** Waktu ronde mulai saat kartu peran ditutup. */
    public Screen start(long now) {
        endsAt = now + ROUND_MS;
        tagReadyAt = now + FIRST_LOCK_MS;
        return isCrew() ? Screen.CREW_MAP : Screen.IMP_LOCK;
    }

    public Player impostor() {
        return role;
    }

    public boolean isCrew() {
        return role != Player.YOU;
    }

    public int tags() {
        return tags;
    }

    public int tasks() {
        return tasks;
    }

    public int missionNumber() {
        return done + 1;
    }

    public int currentMission() {
        return deck.get(done);
    }

    public boolean timedOut() {
        return timedOut;
    }

    public int secondsLeft(long now) {
        return Clock.seconds(endsAt - now);
    }

    public long lockLeft(long now) {
        return Math.max(0, tagReadyAt - now);
    }

    /** Kejadian yang memotong layar sekarang, atau null bila tidak ada. */
    public Screen interrupt(Screen screen, long now) {
        int seconds = secondsLeft(now);
        if (seconds == 0 && tags < TAGS_TO_WIN) {
            timedOut = true;
            return Screen.CREW_WIN;
        }
        if (!isCrew()) {
            tasks = Math.min(TOTAL_MISSIONS, (int) (ROUND_MS / 1000 - seconds) / SECONDS_PER_MISSION);
            if (tasks == TOTAL_MISSIONS && tags < TAGS_TO_WIN) return Screen.CREW_WIN;
        }
        switch (screen) {
            case IMP_LOCK:
            case IMP_REST:
            case IMP_WAIT:
            case IMP_MISSION:
                return now >= tagReadyAt ? huntScreen() : null;
            default:
                boolean attacked = isCrew() && alive && attackAt != 0 && now >= attackAt
                        && done < MissionDealer.PER_CREW;
                return attacked ? tagged() : null;
        }
    }

    // Impostor

    public Screen huntScreen() {
        return tags == 0 ? Screen.IMP_HUNT : tags == 1 ? Screen.IMP_TWO : Screen.IMP_THREE;
    }

    /** Raka mondar-mandir tiap 6 detik di dekat target pertama. */
    public boolean isWatched(long now) {
        return tags == 0 && (now - tagReadyAt) / WITNESS_MS % 2 == 1;
    }

    public Screen tag(boolean watched, long now) {
        tags++;
        tagReadyAt = now + TAG_LOCK_MS;
        if (watched && tags < TAGS_TO_WIN) return Screen.MEETING;
        return tags == 1 ? Screen.IMP_HIT : tags == 2 ? Screen.IMP_SECOND : Screen.IMP_THIRD;
    }

    // Kru dan Arwah

    public Screen mapScreen() {
        if (!alive) return Screen.SPIRIT_MAP;
        return done == 0 ? Screen.CREW_MAP : Screen.CREW_NEXT;
    }

    public Screen readyScreen() {
        if (!alive) return Screen.SPIRIT_READY;
        return done == 0 ? Screen.CREW_READY : Screen.CREW_READY_NEXT;
    }

    /** Pemain sampai di ikon misi. Laporan pertama datang setelah satu misi selesai. */
    public Screen arrive(long now) {
        if (alive && done == 1 && !reported) {
            reported = true;
            endsAt = Math.min(endsAt, now - FIRST_REPORT_MS + ROUND_MS);
            tasks = Math.max(7, tasks);
            tags = 1;
            return Screen.CREW_REPORT;
        }
        arrived = true;
        return readyScreen();
    }

    /** Misi hanya terbuka di dekat ikonnya. Arwah juga harus berjalan ke sana. */
    public Screen openMission() {
        if (!arrived) return mapScreen();
        return alive ? Screen.CREW_MISSION : Screen.SPIRIT_MISSION;
    }

    public Screen completeMission() {
        if (!arrived) return mapScreen();
        done++;
        arrived = false;
        tasks = Math.min(TOTAL_MISSIONS - 1, Math.max(tasks + 1, done * 4 + 1));
        if (done < MissionDealer.PER_CREW) return mapScreen();
        attackAt = 0;
        tasks = TOTAL_MISSIONS - 1;
        return alive ? Screen.CREW_WAIT : Screen.SPIRIT_WATCH;
    }

    private Screen tagged() {
        alive = false;
        arrived = false;
        attackAt = 0;
        tags = 2;
        return Screen.CREW_TAGGED;
    }

    // Rapat

    /** Korban pertama. Mira menggantikan Naya bila Naya adalah Impostor. */
    public Player victim() {
        return role == Player.NAYA ? Player.MIRA : Player.NAYA;
    }

    /** Dua nama di laporan: Impostor dan satu Kru yang kebetulan dekat. */
    public Player[] suspects() {
        Player other = role == Player.DITO ? Player.SARI : Player.DITO;
        return suspectNamedLast ? new Player[]{other, role} : new Player[]{role, other};
    }

    /** target null berarti melewati voting. */
    public Screen vote(Player target) {
        voted = target;
        if (role == Player.YOU || role == target) return Screen.IMP_VOTED;
        return target == null ? Screen.VOTE_SKIPPED : Screen.VOTE_TIE;
    }

    public Player voted() {
        return voted;
    }

    /** Ronde berlanjut setelah rapat. Impostor bisa menyerang lagi 45 detik kemudian. */
    public Screen resumeAfterVote(long now) {
        attackAt = now + TAG_LOCK_MS;
        arrived = false;
        return mapScreen();
    }

    public boolean isWon(Screen result) {
        return isCrew() == (result != Screen.IMP_WIN);
    }

    /** true hanya sekali supaya statistik tidak terhitung ganda. */
    public boolean close() {
        if (closed) return false;
        closed = true;
        return true;
    }
}
