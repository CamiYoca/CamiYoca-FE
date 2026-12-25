package com.camiyoca.app.ui;

import androidx.annotation.LayoutRes;

import com.camiyoca.app.R;
import com.camiyoca.app.game.RadarTimer;

/** Semua layar beserta layout dan lama tampilnya. Durasi 0 berarti menunggu pemain. */
public enum Screen {
    // Akun
    WELCOME(R.layout.screen_welcome),
    LOGIN(R.layout.screen_login),
    REGISTER(R.layout.screen_register),
    PLAYER(R.layout.screen_player),
    FORGOT(R.layout.screen_forgot),
    RESET(R.layout.screen_reset),
    SUCCESS(R.layout.screen_success),

    // Beranda dan room
    HOME(R.layout.screen_home),
    PROFILE(R.layout.screen_profile),
    EDIT(R.layout.screen_edit),
    LOGOUT(R.layout.screen_logout),
    SAFETY(R.layout.screen_safety),
    MODES(R.layout.screen_modes),
    CONFIG(R.layout.screen_config),
    DRAW(R.layout.screen_draw),
    ZONE(R.layout.screen_zone),
    LOBBY(R.layout.screen_lobby, 2_600),
    READY(R.layout.screen_ready),
    INVITE(R.layout.screen_invite),
    JOIN(R.layout.screen_join),
    SCAN(R.layout.screen_scan),
    GUEST(R.layout.screen_guest),
    WAIT(R.layout.screen_wait, 2_600),

    // Undian dan waktu kabur
    HUNTER(R.layout.screen_hunter, 5_000),
    RUNNER(R.layout.screen_runner, 5_000),
    VIP(R.layout.screen_vip, 5_000),
    HOLD(R.layout.screen_hold, 60_000),
    RUN(R.layout.screen_run, 60_000),

    // Hunter
    HUNT(R.layout.screen_hunt, 15_000),
    BLIND(R.layout.screen_blind, 7_500),
    ROYALE(R.layout.screen_royale, 6_500),
    WAVE(R.layout.screen_wave, RadarTimer.ACTIVE_MS),
    HIDDEN(R.layout.screen_hidden, RadarTimer.COOLDOWN_MS - RadarTimer.ACTIVE_MS),
    HUNTER_EDGE(R.layout.screen_h_edge, 3_000),
    HUNTER_OUTSIDE(R.layout.screen_h_outside, 5_000),
    HUNTER_INSIDE(R.layout.screen_h_inside, 3_000),
    NEAR(R.layout.screen_near, 2_000),
    CAUGHT(R.layout.screen_caught, 4_000),
    TAG_MIRA(R.layout.screen_tag_more0, 4_000),
    TAG_DITO(R.layout.screen_tag_more1, 4_000),
    TAG_SARI(R.layout.screen_tag_more2, 4_000),
    LAST(R.layout.screen_last, 11_000),
    LAST_SCAN(R.layout.screen_one_scan, RadarTimer.ACTIVE_MS),
    LAST_NEAR(R.layout.screen_second, 2_000),
    LAST_TAG(R.layout.screen_last_tag, 3_200),
    VIP_TAGGED(R.layout.screen_vipout),
    ALL_FROZEN(R.layout.screen_frozen),

    // Runner
    FREE(R.layout.screen_free, 8_000),
    WARN(R.layout.screen_warn, RadarTimer.ACTIVE_MS),
    RUNNER_EDGE(R.layout.screen_r_edge, 3_000),
    RUNNER_OUTSIDE(R.layout.screen_r_outside, 5_000),
    RUNNER_INSIDE(R.layout.screen_r_inside, 3_000),
    THAW(R.layout.screen_thaw, 3_400),
    SAFE(R.layout.screen_safe, 3_000),
    UNFROZEN(R.layout.screen_unfrozen, 8_000),
    TAG_FEED(R.layout.screen_tag_feed, 4_000),
    ZONE_FEED(R.layout.screen_zone_feed, 4_000),
    FINISH_RUN(R.layout.screen_finish_run, 15_000),
    OUT(R.layout.screen_out),
    ZONE_OUT(R.layout.screen_zone_out, 4_000),
    WATCH_END(R.layout.screen_watch_end, 15_000),
    INFECTED(R.layout.screen_infect),
    SWAP(R.layout.screen_swap),
    CHANGE(R.layout.screen_change),

    // Umum selama ronde
    ZONE_MAP(R.layout.screen_radar),
    RESUME(R.layout.screen_resume),
    SCORE(R.layout.screen_score),
    ESCAPED(R.layout.screen_escaped),

    // Impostor
    IMP_RULES(R.layout.screen_imp_rules),
    IMP_LOBBY(R.layout.screen_imp_lobby),
    IMP_COVER(R.layout.screen_imp_cover),
    IMP_ROLE(R.layout.screen_imp_role),
    IMP_LOCK(R.layout.screen_imp_lock),
    IMP_MISSION(R.layout.screen_mission_impostor),
    IMP_HUNT(R.layout.screen_imp_hunt),
    IMP_HIT(R.layout.screen_imp_hit, 4_000),
    IMP_REST(R.layout.screen_imp_rest),
    IMP_TWO(R.layout.screen_imp_two),
    IMP_SECOND(R.layout.screen_imp_second, 4_000),
    IMP_WAIT(R.layout.screen_imp_wait),
    IMP_THREE(R.layout.screen_imp_three),
    IMP_THIRD(R.layout.screen_imp_third, 4_000),
    IMP_WIN(R.layout.screen_imp_win),
    IMP_QUIT(R.layout.screen_imp_quit),
    CREW_ROLE(R.layout.screen_crew_role),
    CREW_MAP(R.layout.screen_crew_map, 5_000),
    CREW_READY(R.layout.screen_crew_ready),
    CREW_NEXT(R.layout.screen_crew_next, 5_000),
    CREW_READY_NEXT(R.layout.screen_crew_ready2),
    CREW_MISSION(R.layout.screen_mission_crew),
    CREW_REPORT(R.layout.screen_crew_report, 6_000),
    CREW_WAIT(R.layout.screen_crew_wait, 9_000),
    CREW_WIN(R.layout.screen_crew_win),
    MEETING(R.layout.screen_imp_meeting),
    VOTE(R.layout.screen_vote),
    VOTE_SENT(R.layout.screen_sent_vote, 2_200),
    VOTE_SENT_TIE(R.layout.screen_sent_tie, 2_200),
    VOTE_TIE(R.layout.screen_imp_tie),
    VOTE_SKIPPED(R.layout.screen_skip_vote),
    IMP_VOTED(R.layout.screen_imp_voted),
    CREW_TAGGED(R.layout.screen_imp_death),
    SPIRIT_MAP(R.layout.screen_spirit_map, 5_000),
    SPIRIT_READY(R.layout.screen_spirit_ready),
    SPIRIT_MISSION(R.layout.screen_mission_spirit),
    SPIRIT_WATCH(R.layout.screen_spirit_watch, 7_000),

    // Latihan misi
    TRAINING(R.layout.screen_training),
    TRAINING_MISSION(R.layout.screen_mission_training),
    MISSION_SUCCESS(R.layout.screen_m_success);

    @LayoutRes public final int layout;
    public final long durationMs;

    Screen(int layout) {
        this(layout, 0);
    }

    Screen(int layout, long durationMs) {
        this.layout = layout;
        this.durationMs = durationMs;
    }

    /** Hitungan ini tetap berjalan walau pemain membuka peta zona atau konfirmasi keluar. */
    public boolean keepsRunning() {
        switch (this) {
            case RUN:
            case HOLD:
            case RUNNER_OUTSIDE:
            case HUNTER_OUTSIDE:
            case FINISH_RUN:
            case WAVE:
            case WARN:
            case LAST_SCAN:
            case HIDDEN:
            case CREW_REPORT:
                return true;
            default:
                return false;
        }
    }
}
