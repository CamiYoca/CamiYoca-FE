package com.camiyoca.app.impostor;

import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.IdRes;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Clock;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.mission.Mission;
import com.camiyoca.app.mission.MissionType;
import com.camiyoca.app.room.RoomActivity;
import com.camiyoca.app.room.RoomData;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Effects;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;

import java.util.Random;

/** Mode Impostor: lobi, peran rahasia, misi, rapat, voting, dan latihan misi. */
public final class ImpostorActivity extends ScreenActivity {
    private static final int NOTHING = -1;
    private static final int SKIP = 4;
    private static final String[] VOTE_STATES = {"raka", "mira", "dito", "sari", "skip"};
    private static final int[] VOTE_BUTTONS = {
            R.id.btn_raka, R.id.btn_mira, R.id.btn_dito, R.id.btn_sari, R.id.btn_lewati_voting};
    private static final int[] VOTE_CONFIRMS = {
            R.id.konfirmasi_suara, R.id.konfirmasi_suara_2, R.id.konfirmasi_suara_3,
            R.id.konfirmasi_suara_4, R.id.konfirmasi_suara_5};
    private static final int[] TRAINING_BUTTONS = {
            R.id.btn_sambungkan_sinyal, R.id.btn_kunci_frekuensi, R.id.btn_sambungkan_kabel,
            R.id.btn_ingat_urutan, R.id.btn_kalibrasi_radar, R.id.btn_susun_fragmen,
            R.id.btn_tangkap_ikan, R.id.btn_buka_brankas, R.id.btn_cari_yang_berbeda,
            R.id.btn_urutkan_gelembung};

    private final Random random = new Random();
    private RoomData data;
    private ImpostorGame game;
    /** true sejak kartu peran ditutup sampai layar hasil. */
    private boolean playing;
    private boolean tagging;
    private boolean watched;
    private int choice = NOTHING;
    private Screen voteResult;
    private MissionType training = MissionType.SIGNAL;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        data = new RoomData(this, app());
        if (state != null || data.account() == null) {
            // Proses sempat dimatikan sistem, jadi ronde lama tidak bisa dilanjutkan.
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        show(Screen.IMP_RULES, Motion.NONE);
    }

    @Override
    protected ScreenData data() {
        return data;
    }

    @Override
    protected DesignLayout createView(Screen next) {
        DesignLayout view = super.createView(next);
        MissionType mission = missionOn(next);
        if (mission != null) addBoard(mission.layout, view);
        return view;
    }

    private MissionType missionOn(Screen screen) {
        switch (screen) {
            case TRAINING_MISSION:
                return training;
            case IMP_MISSION:
                return MissionType.SIGNAL;
            case CREW_MISSION:
            case SPIRIT_MISSION:
                return MissionType.values()[game.currentMission()];
            default:
                return null;
        }
    }

    @Override
    protected void onShow(Screen screen, DesignLayout view, boolean resumed) {
        tagging = false;
        if (find(R.id.btn_kembali) != null) click(R.id.btn_kembali, () -> onBack(screen));
        if (find(R.id.btn_keluar) != null) {
            click(R.id.btn_keluar, () -> showOver(Screen.IMP_QUIT, Motion.FADE));
        }
        MissionType mission = missionOn(screen);
        if (mission != null) mission.create().attach(view, new MissionHost(screen));
        if (!resumed) Effects.burst(view);

        switch (screen) {
            case IMP_RULES:
                app().room().leaveSeats();
                click(R.id.btn_buka_lobi, () -> go(Screen.IMP_LOBBY));
                click(R.id.btn_latihan_misi, () -> go(Screen.TRAINING));
                break;
            case IMP_LOBBY:
                app().room().takeSeats();
                view.bind(data);
                click(R.id.btn_mulai_ronde, () -> {
                    game = ImpostorGame.draw(random);
                    go(Screen.IMP_COVER);
                });
                break;
            case IMP_COVER:
                click(R.id.btn_buka_kartu,
                        () -> go(game.isCrew() ? Screen.CREW_ROLE : Screen.IMP_ROLE));
                break;
            case CREW_ROLE:
            case IMP_ROLE:
                click(R.id.btn_sembunyikan_kartu, () -> {
                    playing = true;
                    go(game.start(now()));
                });
                break;
            case CREW_MAP:
            case CREW_NEXT:
            case SPIRIT_MAP:
                showMap(screen, view);
                break;
            case CREW_READY:
            case CREW_READY_NEXT:
            case SPIRIT_READY:
                showMap(screen, view);
                click(R.id.btn_buka_misi, () -> go(game.openMission()));
                break;
            case CREW_REPORT:
                if (game.impostor() == Player.NAYA) swapNayaAndMira(view);
                setText(R.id.info_laporan, getString(R.string.report_tagged, name(game.victim())));
                break;
            case CREW_TAGGED:
                click(R.id.btn_lihat_peta, () -> go(Screen.SPIRIT_MAP));
                break;
            case IMP_LOCK:
                click(R.id.btn_buka_misi, () -> go(Screen.IMP_MISSION));
                break;
            case IMP_HUNT:
                click(R.id.btn_tag_naya, () -> tag(R.id.btn_tag_naya));
                break;
            case IMP_TWO:
                click(R.id.btn_tag_sari, () -> tag(R.id.btn_tag_sari));
                break;
            case IMP_THREE:
                click(R.id.btn_tag_dito, () -> tag(R.id.btn_tag_dito));
                break;
            case IMP_HIT:
            case IMP_SECOND:
                click(R.id.btn_lanjut_main, () -> onTimeout(screen));
                break;
            case IMP_THIRD:
                click(R.id.btn_lihat_hasil_ronde, () -> onTimeout(screen));
                break;
            case MEETING:
                showMeeting(view);
                click(R.id.btn_mulai_voting, () -> go(Screen.VOTE));
                break;
            case VOTE:
                bindVote(view);
                break;
            case VOTE_SENT:
            case VOTE_SENT_TIE:
                if (game.impostor() == Player.NAYA) swapNayaAndMira(view);
                break;
            case VOTE_TIE:
                showTie(view);
                click(R.id.btn_lanjut_main, () -> go(game.resumeAfterVote(now())));
                break;
            case VOTE_SKIPPED:
                click(R.id.btn_lanjut_main, () -> go(game.resumeAfterVote(now())));
                break;
            case CREW_WIN:
            case IMP_VOTED:
            case IMP_WIN:
                showResult(screen, view, resumed);
                break;
            case IMP_QUIT:
                click(R.id.btn_lanjut_main, () -> returnToHeld(Motion.FADE));
                click(R.id.btn_keluar_ronde, () -> leave(RESULT_CANCELED));
                break;
            case TRAINING:
                bindTraining();
                break;
            case TRAINING_MISSION:
                setText(R.id.nomor_misi, getString(R.string.mission_number,
                        training.ordinal() + 1, MissionType.values().length));
                break;
            case MISSION_SUCCESS:
                click(R.id.btn_pilih_misi_lain, () -> go(Screen.TRAINING));
                break;
            default:
                break;
        }
    }

    // Waktu

    @Override
    protected boolean needsTicks(Screen screen) {
        return playing && screen != Screen.IMP_QUIT;
    }

    @Override
    protected void onTick(Screen screen, DesignLayout view, long now, long left) {
        if (!needsTicks(screen)) return;
        Screen interrupt = game.interrupt(screen, now);
        if (interrupt != null) {
            go(interrupt);
            return;
        }
        setText(R.id.jam_impostor, Clock.format(game.secondsLeft(now)));
        setText(R.id.tag_tim, getString(R.string.tag_progress, game.tags()));
        setText(R.id.tugas_tim, getString(R.string.task_progress, game.tasks()));
        switch (screen) {
            case CREW_MAP:
            case CREW_NEXT:
            case SPIRIT_MAP:
                int metres = (int) Math.ceil(5 + 19f * left / durationOf(screen));
                setText(R.id.jarak_misi, getString(R.string.metres, Math.max(6, metres)));
                break;
            case CREW_REPORT:
                int seconds = Math.max(1, Clock.seconds(left));
                setText(R.id.timer_rapat, getString(R.string.meeting_in, seconds));
                view.setChildWidth(find(R.id.progres_rapat), 350f * left / durationOf(screen));
                break;
            case IMP_LOCK:
            case IMP_REST:
            case IMP_WAIT:
                setText(R.id.sisa_kunci,
                        getString(R.string.tag_locked, Clock.formatMs(game.lockLeft(now))));
                break;
            case IMP_HUNT:
            case IMP_TWO:
            case IMP_THREE:
                if (!tagging) showWitness(now);
                break;
            default:
                break;
        }
    }

    @Override
    protected void onTimeout(Screen screen) {
        switch (screen) {
            case CREW_MAP:
            case CREW_NEXT:
            case SPIRIT_MAP:
                go(game.arrive(now()));
                break;
            case CREW_REPORT:
                go(Screen.MEETING);
                break;
            case CREW_WAIT:
            case SPIRIT_WATCH:
                go(Screen.CREW_WIN);
                break;
            case IMP_HIT:
                go(Screen.IMP_REST);
                break;
            case IMP_SECOND:
                go(Screen.IMP_WAIT);
                break;
            case IMP_THIRD:
                go(Screen.IMP_WIN);
                break;
            case VOTE_SENT:
            case VOTE_SENT_TIE:
                go(voteResult);
                break;
            default:
                throw new IllegalStateException("Layar tanpa batas waktu: " + screen);
        }
    }

    private void go(Screen next) {
        show(next, Motion.FADE);
    }

    // Impostor

    private void showWitness(long now) {
        watched = game.isWatched(now);
        setText(R.id.info_pos, getString(watched ? R.string.witness_near : R.string.witness_none));
        this.<TextView>find(R.id.info_pos)
                .setTextColor(getColor(watched ? R.color.danger : R.color.safe));
    }

    private void tag(@IdRes int button) {
        if (tagging) return;
        tagging = true;
        boolean seen = watched;
        find(button).setEnabled(false);
        setText(R.id.aksi, getString(R.string.tagging));
        later(ImpostorGame.TAG_HOLD_MS, () -> go(game.tag(seen, now())));
    }

    // Kru dan Arwah

    private void showMap(Screen screen, DesignLayout view) {
        MissionMap.place(view, screen, game.currentMission());
        setText(R.id.urutan_misi, getString(R.string.mission_order, game.missionNumber()));
    }

    /** Naya jadi Impostor, maka Mira yang kena tag dan kartunya bertukar tempat. */
    private void swapNayaAndMira(DesignLayout view) {
        view.swapPersons(Player.NAYA.ordinal(), Player.MIRA.ordinal(), data);
    }

    // Rapat dan voting

    private void showMeeting(DesignLayout view) {
        if (game.impostor() == Player.NAYA) swapNayaAndMira(view);
        if (game.isCrew()) {
            Player[] suspects = game.suspects();
            setText(R.id.laporan, getString(R.string.report_crew,
                    name(game.victim()), name(suspects[0]), name(suspects[1])));
            return;
        }
        setText(R.id.laporan, getString(R.string.report_impostor));
        TextView role = find(R.id.peran_pertandingan);
        role.setText(R.string.impostor_role);
        role.setTextColor(getColor(R.color.impostor));
        this.<ImageView>find(R.id.ikon_peran).setImageResource(R.drawable.art_impostor);
    }

    private void bindVote(DesignLayout view) {
        choice = NOTHING;
        if (game.impostor() == Player.NAYA) {
            swapNayaAndMira(view);
            String naya = getString(R.string.player_naya);
            setText(R.id.nama_kandidat_1, naya);
            setText(R.id.nama_kandidat_1_2, naya);
            setText(R.id.nama_arwah, getString(R.string.player_mira));
            setText(R.id.konfirmasi_suara_2, getString(R.string.vote_send_for, naya));
            find(R.id.btn_mira).setContentDescription(naya);
        }
        setText(R.id.petunjuk_suara, getString(R.string.vote_hint, name(game.victim())));
        for (int i = 0; i < VOTE_BUTTONS.length; i++) {
            int option = i;
            click(VOTE_BUTTONS[i], () -> choose(view, option));
        }
        click(R.id.btn_kirim_suara, this::sendVote);
        showChoice(view);
    }

    private void choose(DesignLayout view, int option) {
        choice = choice == option ? NOTHING : option;
        showChoice(view);
        if (choice != NOTHING && choice != SKIP) {
            Effects.hop(view, view.findPerson(candidate(choice).ordinal()));
        }
    }

    private void showChoice(DesignLayout view) {
        view.showState(choice == NOTHING ? "none" : VOTE_STATES[choice]);
        for (int i = 0; i < VOTE_BUTTONS.length; i++) {
            find(VOTE_BUTTONS[i]).setSelected(i == choice);
        }
        View send = find(R.id.btn_kirim_suara);
        send.setEnabled(choice != NOTHING);
        send.setContentDescription(choice == NOTHING ? getString(R.string.kirim_suara)
                : this.<TextView>find(VOTE_CONFIRMS[choice]).getText());
    }

    private Player candidate(int option) {
        switch (option) {
            case 0:
                return Player.RAKA;
            case 1:
                return game.impostor() == Player.NAYA ? Player.NAYA : Player.MIRA;
            case 2:
                return Player.DITO;
            case 3:
                return Player.SARI;
            default:
                return null;
        }
    }

    private void sendVote() {
        voteResult = game.vote(candidate(choice));
        go(voteResult == Screen.VOTE_TIE ? Screen.VOTE_SENT_TIE : Screen.VOTE_SENT);
    }

    private void showTie(DesignLayout view) {
        setText(R.id.hasil_voting, getString(R.string.vote_tie,
                name(game.impostor()), name(game.voted())));
        view.setPerson(find(R.id.ikan_kiri), game.impostor().ordinal(), data);
        view.setPerson(find(R.id.ikan_kanan), game.voted().ordinal(), data);
    }

    // Hasil

    private void showResult(Screen screen, DesignLayout view, boolean resumed) {
        playing = false;
        Player impostor = game.impostor();
        ImageView avatar = find(R.id.avatar_impostor);
        ImageView title = find(R.id.nama_impostor);
        TextView note = find(R.id.keterangan_pemain);
        view.setPerson(avatar, impostor.ordinal(), data);
        title.setImageResource(impostor.title);
        title.setContentDescription(getString(R.string.impostor_reveal, name(impostor)));
        view.place(title, 128, 528.38f, 134, 53);
        if (screen == Screen.IMP_VOTED) {
            note.setText(getString(R.string.vote_total, game.isCrew()
                    ? name(impostor) : getString(R.string.vote_total_you)));
        }
        if (screen == Screen.CREW_WIN && game.timedOut()) {
            setText(R.id.alasan_hasil, getString(R.string.impostor_timeout));
        }
        if (!resumed) {
            ImageView mask = new ImageView(this);
            view.addAt(mask, view.indexOfChild(avatar) + 1, 87, 241, 216, 216);
            Effects.unmask(view, mask, avatar, title, note);
        }
        if (game.close()) {
            app().accounts().addRound(data.account().email, game.isWon(screen),
                    game.isCrew() ? 0 : game.tags());
        }
        click(R.id.btn_main_lagi, () -> go(Screen.IMP_LOBBY));
        click(R.id.btn_kembali_ke_beranda, () -> leave(RESULT_CANCELED));
    }

    // Latihan

    private void bindTraining() {
        for (int i = 0; i < TRAINING_BUTTONS.length; i++) {
            MissionType type = MissionType.values()[i];
            click(TRAINING_BUTTONS[i], () -> {
                training = type;
                go(Screen.TRAINING_MISSION);
            });
        }
    }

    private final class MissionHost implements Mission.Host {
        private final Screen screen;

        MissionHost(Screen screen) {
            this.screen = screen;
        }

        @Override
        public void later(long delayMs, Runnable action) {
            ImpostorActivity.this.later(delayMs, action);
        }

        @Override
        public void onMissionSolved() {
            if (screen == Screen.TRAINING_MISSION) go(Screen.MISSION_SUCCESS);
            else if (screen == Screen.IMP_MISSION) go(Screen.IMP_LOCK);
            else go(game.completeMission());
        }
    }

    @Override
    protected boolean onBack(Screen screen) {
        switch (screen) {
            case IMP_RULES:
                leave(RoomActivity.RESULT_MODES);
                return true;
            case IMP_LOBBY:
            case TRAINING:
                go(Screen.IMP_RULES);
                return true;
            case IMP_COVER:
            case CREW_ROLE:
            case IMP_ROLE:
                go(Screen.IMP_LOBBY);
                return true;
            case TRAINING_MISSION:
            case MISSION_SUCCESS:
                go(Screen.TRAINING);
                return true;
            case CREW_MISSION:
            case SPIRIT_MISSION:
                go(game.readyScreen());
                return true;
            case IMP_MISSION:
                go(Screen.IMP_LOCK);
                return true;
            case VOTE:
                go(Screen.MEETING);
                return true;
            case IMP_QUIT:
                returnToHeld(Motion.FADE);
                return true;
            case CREW_WIN:
            case IMP_VOTED:
            case IMP_WIN:
                leave(RESULT_CANCELED);
                return true;
            default:
                if (find(R.id.btn_keluar) != null) showOver(Screen.IMP_QUIT, Motion.FADE);
                return true;
        }
    }

    private void leave(int result) {
        setResult(result);
        finish();
    }

    private String name(Player player) {
        return getString(player.label);
    }
}
