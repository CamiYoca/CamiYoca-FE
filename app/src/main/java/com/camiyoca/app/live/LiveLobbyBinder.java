package com.camiyoca.app.live;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.ui.DesignLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Mengisi layout referensi lobi, undangan, voting, dan hasil ronde dengan data asli dari server. */
final class LiveLobbyBinder {
    private static final int[] AVATAR_IDS = {
            R.id.avatar_0, R.id.avatar_1, R.id.avatar_2, R.id.avatar_3, R.id.avatar_4, R.id.avatar_5};
    private static final int[] NAME_IDS = {
            R.id.nama_0, R.id.nama_1, R.id.nama_2, R.id.nama_3, R.id.nama_4, R.id.nama_5};
    private static final int[] STATUS_IDS = {
            R.id.status_0, R.id.status_1, R.id.status_2, R.id.status_3, R.id.status_4, R.id.status_5};
    private static final int[] ROW_IDS = {
            R.id.baris_0, R.id.baris_1, R.id.baris_2, R.id.baris_3, R.id.baris_4, R.id.baris_5};

    private static final int[] VOTE_AVATAR_IDS = {
            R.id.vote_avatar_0, R.id.vote_avatar_1, R.id.vote_avatar_2, R.id.vote_avatar_3};
    private static final int[] VOTE_NAME_A_IDS = {
            R.id.nama_kandidat_0, R.id.nama_kandidat_1, R.id.nama_kandidat_2, R.id.nama_kandidat_3};
    private static final int[] VOTE_NAME_B_IDS = {
            R.id.nama_kandidat_0_2, R.id.nama_kandidat_1_2, R.id.nama_kandidat_2_2, R.id.nama_kandidat_3_2};
    private static final int[] VOTE_CONFIRM_IDS = {
            R.id.konfirmasi_suara, R.id.konfirmasi_suara_2, R.id.konfirmasi_suara_3, R.id.konfirmasi_suara_4};
    private static final int[] VOTE_BUTTON_IDS = {
            R.id.btn_raka, R.id.btn_mira, R.id.btn_dito, R.id.btn_sari};
    private static final String[] VOTE_STATES = {"raka", "mira", "dito", "sari"};
    private static final int[] SENT_AVATAR_IDS = {
            R.id.sent_avatar_0, R.id.sent_avatar_1, R.id.sent_avatar_2, R.id.sent_avatar_3, R.id.sent_avatar_4};
    private static final int[] SENT_BADGE_IDS = {
            R.id.sent_badge_0, R.id.sent_badge_1, R.id.sent_badge_2, R.id.sent_badge_3, R.id.sent_badge_4};
    private static final int[] SENT_CHECK_IDS = {
            R.id.sent_check_0, R.id.sent_check_1, R.id.sent_check_2, R.id.sent_check_3, R.id.sent_check_4};

    private LiveLobbyBinder() {}

    static void bindLobby(DesignLayout view, JSONObject snapshot, String userId,
                          String areaName, BiConsumer<String, String> onKickCandidate) {
        if (snapshot == null) return;
        String code = snapshot.optString("code", "");
        String hostId = snapshot.optString("hostId", "");
        boolean isHost = userId.equals(hostId);
        JSONObject settings = snapshot.optJSONObject("settings");
        JSONArray members = snapshot.optJSONArray("members");
        if (settings == null || members == null) return;

        String mode = settings.optString("mode", "classic");
        int radius = settings.optInt("radius", 100);
        boolean impostor = "impostor".equals(mode);
        int minPlayers = impostor ? 6 : 2;

        setText(view, R.id.kode_room, code);
        ImageView qr = view.findViewById(R.id.qr_room);
        if (qr != null) {
            Bitmap bmp = QrCode.forRoom(code);
            if (bmp != null) qr.setImageBitmap(bmp);
        }

        String loc = (areaName == null || areaName.isEmpty()) ? "Radius " + radius + " m" : areaName;
        setText(view, R.id.info_mode, loc + "  ·  " + radius + " m  ·  10 menit");

        int total = members.length();
        int readyCount = 0;
        String firstNotReady = null;
        String hostName = "Host";
        for (int i = 0; i < total; i++) {
            JSONObject m = members.optJSONObject(i);
            if (m == null) continue;
            String id = m.optString("id");
            String name = m.optString("name", "Pemain");
            if (id.equals(hostId)) hostName = name;
            if (m.optBoolean("ready")) readyCount++;
            else if (firstNotReady == null) firstNotReady = name;
        }
        boolean allReady = total >= minPlayers && readyCount == total;

        setText(view, R.id.jumlah_pemain, total + " / 6 PEMAIN");
        TextView readyView = view.findViewById(R.id.jumlah_siap);
        if (readyView != null) {
            readyView.setText(allReady ? "Semua siap" : readyCount + " siap");
            readyView.setTextColor(allReady ? 0xff006843 : 0xff9c400a);
        }

        for (int i = 0; i < 6; i++) {
            ImageView avatar = view.findViewById(AVATAR_IDS[i]);
            TextView nameView = view.findViewById(NAME_IDS[i]);
            TextView statusView = view.findViewById(STATUS_IDS[i]);
            View rowHit = view.findViewById(ROW_IDS[i]);
            if (i < total) {
                JSONObject m = members.optJSONObject(i);
                String id = m.optString("id");
                String name = m.optString("name", "Pemain");
                boolean me = id.equals(userId);
                boolean memberHost = id.equals(hostId);
                boolean ready = m.optBoolean("ready");
                int avIdx = Math.floorMod(m.optInt("avatar", i), 6);

                if (avatar != null) {
                    avatar.setVisibility(View.VISIBLE);
                    avatar.setImageResource(Player.avatar(avIdx));
                }
                if (nameView != null) {
                    nameView.setVisibility(View.VISIBLE);
                    nameView.setText(me ? name + " (kamu)" : name);
                }
                if (statusView != null) {
                    statusView.setVisibility(View.VISIBLE);
                    if (memberHost) {
                        statusView.setText("Host");
                        statusView.setTextColor(0xff1053bd);
                    } else if (ready) {
                        statusView.setText("Siap");
                        statusView.setTextColor(0xff006843);
                    } else {
                        statusView.setText("Belum siap");
                        statusView.setTextColor(0xffa13d11);
                    }
                }
                if (rowHit != null) {
                    if (isHost && !me && onKickCandidate != null) {
                        rowHit.setVisibility(View.VISIBLE);
                        rowHit.setContentDescription("Keluarkan " + name);
                        rowHit.setOnClickListener(v -> onKickCandidate.accept(id, name));
                    } else {
                        rowHit.setVisibility(View.GONE);
                        rowHit.setOnClickListener(null);
                    }
                }
            } else {
                if (avatar != null) avatar.setVisibility(View.GONE);
                if (nameView != null) nameView.setVisibility(View.GONE);
                if (statusView != null) statusView.setVisibility(View.GONE);
                if (rowHit != null) {
                    rowHit.setVisibility(View.GONE);
                    rowHit.setOnClickListener(null);
                }
            }
        }

        TextView waitNote = view.findViewById(R.id.status_tunggu);
        if (waitNote != null) {
            if (isHost) {
                if (total < minPlayers) {
                    waitNote.setText("Bagikan kode/QR · Perlu min. " + minPlayers + " pemain");
                } else if (firstNotReady != null) {
                    waitNote.setText("Menunggu " + firstNotReady + " bersiap…");
                } else {
                    waitNote.setText(impostor ? "Peran diundi secara rahasia." : "Semua pemain siap.");
                }
            } else {
                waitNote.setText("Menunggu " + hostName + " memulai ronde…");
            }
        }

        // Khusus Lobi Impostor: tombol bawah menyesuaikan Host vs Tamu
        if (impostor) {
            TextView actionLabel = view.findViewById(R.id.aksi);
            View actionBtn = view.findViewById(R.id.btn_mulai_ronde);
            if (actionLabel != null && actionBtn != null) {
                if (isHost) {
                    actionLabel.setText(allReady ? "Mulai ronde" : "Undang teman (" + total + "/6)");
                } else {
                    boolean mine = false;
                    for (int i = 0; i < total; i++) {
                        JSONObject m = members.optJSONObject(i);
                        if (m != null && userId.equals(m.optString("id"))) mine = m.optBoolean("ready");
                    }
                    actionLabel.setText(mine ? "Batalkan siap" : "Saya siap");
                }
            }
        }
    }

    static void bindInvite(DesignLayout view, JSONObject snapshot, String areaName, Runnable onShare) {
        if (snapshot == null) return;
        String code = snapshot.optString("code", "");
        setText(view, R.id.kode_room, code);
        setText(view, R.id.judul_lokasi,
                (areaName == null || areaName.isEmpty()) ? "Room CamiYoca" : areaName);
        ImageView qr = view.findViewById(R.id.qr_room);
        if (qr != null) {
            Bitmap bmp = QrCode.forRoom(code);
            if (bmp != null) qr.setImageBitmap(bmp);
        }
        View share = view.findViewById(R.id.btn_bagikan);
        if (share != null && onShare != null) share.setOnClickListener(v -> onShare.run());
    }

    static void bindMatchResult(DesignLayout view, JSONObject snapshot, String userId,
                                Map<String, JSONObject> membersById) {
        if (snapshot == null) return;
        JSONObject game = snapshot.optJSONObject("game");
        if (game == null) return;
        JSONObject result = game.optJSONObject("result");
        JSONArray players = game.optJSONArray("players");
        if (result == null || players == null) return;

        String code = snapshot.optString("code", "");
        setText(view, R.id.hasil_kode, "HASIL RONDE  /  " + code);
        setText(view, R.id.alasan_hasil, reasonLabel(result.optString("reason")));

        long startsAt = game.optLong("startsAt");
        long endsAt = game.optLong("endsAt");
        long endedAt = result.optLong("at", game.optLong("now"));
        long durationMs = Math.max(0L, Math.min(endsAt - startsAt, endedAt - startsAt));
        long leftMs = Math.max(0L, endsAt - endedAt);
        setText(view, R.id.durasi_ronde, formatMmSs(durationMs));
        setText(view, R.id.sisa_waktu_hasil, formatMmSs(leftMs));

        // Urutkan Hunter dulu lalu Runner supaya mudah dibaca seperti desain referensi.
        List<JSONObject> ordered = new ArrayList<>();
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p != null && "hunter".equals(p.optString("role"))) ordered.add(p);
        }
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p != null && !"hunter".equals(p.optString("role"))) ordered.add(p);
        }

        for (int i = 0; i < 6; i++) {
            ImageView avatar = view.findViewById(AVATAR_IDS[i]);
            TextView nameView = view.findViewById(NAME_IDS[i]);
            TextView statusView = view.findViewById(STATUS_IDS[i]);
            if (i < ordered.size()) {
                JSONObject p = ordered.get(i);
                String id = p.optString("id");
                JSONObject member = membersById.get(id);
                String name = member == null ? "Pemain" : member.optString("name", "Pemain");
                int avIdx = member == null ? (i % 6) : Math.floorMod(member.optInt("avatar", i), 6);
                boolean me = id.equals(userId);
                String role = p.optString("role");
                String st = p.optString("status");
                String exit = p.optString("exitReason");
                int tags = p.optInt("tags");

                if (avatar != null) {
                    avatar.setVisibility(View.VISIBLE);
                    avatar.setImageResource(Player.avatar(avIdx));
                }
                if (nameView != null) {
                    nameView.setVisibility(View.VISIBLE);
                    nameView.setText(me ? name + " (kamu)" : name);
                }
                if (statusView != null) {
                    statusView.setVisibility(View.VISIBLE);
                    if ("hunter".equals(role)) {
                        statusView.setText(tags > 0 ? "Hunter · " + tags + " tag" : "Hunter");
                        statusView.setTextColor(0xff98400f);
                    } else if ("frozen".equals(st)) {
                        statusView.setText("Beku");
                        statusView.setTextColor(0xff405575);
                    } else if ("out".equals(st) || "left".equals(st)) {
                        statusView.setText("zone".equals(exit) ? "Keluar zona"
                                : "tag".equals(exit) ? "Kena tag" : "Keluar");
                        statusView.setTextColor(0xff9a3622);
                    } else if ("vip".equals(role)) {
                        statusView.setText("VIP · Lolos");
                        statusView.setTextColor(0xff087451);
                    } else {
                        statusView.setText("Lolos");
                        statusView.setTextColor(0xff087451);
                    }
                }
            } else {
                if (avatar != null) avatar.setVisibility(View.GONE);
                if (nameView != null) nameView.setVisibility(View.GONE);
                if (statusView != null) statusView.setVisibility(View.GONE);
            }
        }
    }

    static void bindImpostorResult(DesignLayout view, JSONObject snapshot, String userId,
                                   Map<String, JSONObject> membersById) {
        if (snapshot == null) return;
        JSONObject game = snapshot.optJSONObject("game");
        if (game == null) return;
        JSONObject result = game.optJSONObject("result");
        JSONArray players = game.optJSONArray("players");
        if (result == null || players == null) return;

        JSONObject imp = null;
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p != null && "impostor".equals(p.optString("role"))) {
                imp = p;
                break;
            }
        }
        String impId = imp == null ? "" : imp.optString("id");
        JSONObject member = membersById.get(impId);
        String impName = member == null ? "Impostor" : member.optString("name", "Impostor");
        int avIdx = member == null ? 3 : Math.floorMod(member.optInt("avatar", 3), 6);
        boolean iAmImp = userId.equals(impId);

        setText(view, R.id.alasan_hasil, reasonLabel(result.optString("reason")));
        setText(view, R.id.nama_impostor_teks, iAmImp ? impName + " (kamu)" : impName);
        ImageView av = view.findViewById(R.id.avatar_impostor);
        if (av != null) av.setImageResource(Player.avatar(avIdx));

        String reason = result.optString("reason");
        String note;
        if ("voted".equals(reason)) note = impName + " dikeluarkan lewat voting";
        else if ("three_tags".equals(reason)) note = "3 dari 3 tag berhasil";
        else if ("tasks".equals(reason)) note = "Penyamaran terbongkar";
        else note = reasonLabel(reason);
        setText(view, R.id.keterangan_pemain, note);
    }

    /** Mengisi layar voting 6 kartu dengan 4 kandidat aktif, kartu diri sendiri, dan kartu korban. */
    static List<String> bindVoting(DesignLayout view, JSONObject game, String userId,
                                   Map<String, JSONObject> membersById,
                                   String selectedId, boolean skipSelected,
                                   Consumer<String> onSelectCandidate, Runnable onSelectSkip,
                                   Runnable onSubmit) {
        JSONObject meeting = game.optJSONObject("meeting");
        JSONArray players = game.optJSONArray("players");
        List<String> candidates = new ArrayList<>();
        if (meeting == null || players == null) return candidates;

        String victimId = meeting.optString("victimId");
        JSONObject victimMember = membersById.get(victimId);
        String victimName = victimMember == null ? "Pemain" : victimMember.optString("name", "Pemain");

        // Kumpulkan hingga 4 kandidat aktif (selain diri sendiri dan korban/arwah).
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p == null) continue;
            String id = p.optString("id");
            if (id.equals(userId) || !"active".equals(p.optString("status"))) continue;
            if (candidates.size() < 4) candidates.add(id);
        }

        setText(view, R.id.petunjuk_suara, victimName + " kena tag. Pilih satu dari " + candidates.size() + " pemain.");

        // Kartu diri sendiri & korban
        JSONObject selfMember = membersById.get(userId);
        ImageView selfAv = view.findViewById(R.id.vote_avatar_self);
        if (selfAv != null && selfMember != null) {
            selfAv.setImageResource(Player.avatar(Math.floorMod(selfMember.optInt("avatar", 0), 6)));
        }
        ImageView victimAv = view.findViewById(R.id.vote_avatar_victim);
        if (victimAv != null && victimMember != null) {
            victimAv.setImageResource(Player.avatar(Math.floorMod(victimMember.optInt("avatar", 1), 6)));
        }
        setText(view, R.id.nama_arwah, victimName);

        String activeState = skipSelected ? "skip" : "none";
        for (int i = 0; i < 4; i++) {
            ImageView av = view.findViewById(VOTE_AVATAR_IDS[i]);
            TextView nameA = view.findViewById(VOTE_NAME_A_IDS[i]);
            TextView nameB = view.findViewById(VOTE_NAME_B_IDS[i]);
            TextView confirm = view.findViewById(VOTE_CONFIRM_IDS[i]);
            View hit = view.findViewById(VOTE_BUTTON_IDS[i]);
            if (i < candidates.size()) {
                String cid = candidates.get(i);
                JSONObject m = membersById.get(cid);
                String cname = m == null ? "Pemain" : m.optString("name", "Pemain");
                int avIdx = m == null ? (i % 6) : Math.floorMod(m.optInt("avatar", i), 6);
                if (av != null) {
                    av.setVisibility(View.VISIBLE);
                    av.setImageResource(Player.avatar(avIdx));
                }
                if (nameA != null) nameA.setText(cname);
                if (nameB != null) nameB.setText(cname);
                if (confirm != null) confirm.setText("Kirim suara untuk " + cname);
                if (cid.equals(selectedId)) activeState = VOTE_STATES[i];
                if (hit != null) {
                    hit.setVisibility(View.VISIBLE);
                    hit.setEnabled(true);
                    final String target = cid;
                    hit.setOnClickListener(v -> onSelectCandidate.accept(target));
                }
            } else {
                if (av != null) av.setVisibility(View.INVISIBLE);
                if (nameA != null) nameA.setText("—");
                if (nameB != null) nameB.setText("—");
                if (hit != null) {
                    hit.setEnabled(false);
                    hit.setOnClickListener(null);
                }
            }
        }

        view.showState(activeState);
        View skipHit = view.findViewById(R.id.btn_lewati_voting);
        if (skipHit != null) skipHit.setOnClickListener(v -> onSelectSkip.run());
        View sendHit = view.findViewById(R.id.btn_kirim_suara);
        if (sendHit != null) {
            boolean ready = !"none".equals(activeState);
            sendHit.setEnabled(ready);
            sendHit.setOnClickListener(ready ? v -> onSubmit.run() : null);
        }
        return candidates;
    }

    /** Mengisi layar Suara Terkirim dari daftar pemilih aktif dan votedIds server. */
    static void bindSentVote(DesignLayout view, JSONObject game, Map<String, JSONObject> membersById) {
        JSONObject meeting = game == null ? null : game.optJSONObject("meeting");
        JSONArray players = game == null ? null : game.optJSONArray("players");
        if (meeting == null || players == null) return;

        java.util.Set<String> votedSet = new java.util.HashSet<>();
        JSONArray votedIds = meeting.optJSONArray("votedIds");
        if (votedIds != null) {
            for (int i = 0; i < votedIds.length(); i++) votedSet.add(votedIds.optString(i));
        }

        List<String> voters = new ArrayList<>();
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p != null && "active".equals(p.optString("status"))) {
                voters.add(p.optString("id"));
            }
        }
        // Urutkan yang sudah memilih di kiri, yang masih menunggu di kanan.
        voters.sort((a, b) -> Boolean.compare(votedSet.contains(b), votedSet.contains(a)));

        int total = voters.size();
        int done = 0;
        for (String id : voters) if (votedSet.contains(id)) done++;
        int remaining = Math.max(0, total - done);

        setText(view, R.id.sent_status, remaining == 0
                ? "Semua suara sudah masuk…"
                : remaining == 1 ? "Menunggu 1 pemain lagi…" : "Menunggu " + remaining + " pemain lagi…");
        setText(view, R.id.sent_count, done + " dari " + total + " pemain sudah memilih");

        for (int i = 0; i < 5; i++) {
            ImageView av = view.findViewById(SENT_AVATAR_IDS[i]);
            View badge = view.findViewById(SENT_BADGE_IDS[i]);
            View check = view.findViewById(SENT_CHECK_IDS[i]);
            if (i < total) {
                String id = voters.get(i);
                JSONObject m = membersById.get(id);
                int avIdx = m == null ? (i % 6) : Math.floorMod(m.optInt("avatar", i), 6);
                boolean voted = votedSet.contains(id);
                if (av != null) {
                    av.setVisibility(View.VISIBLE);
                    av.setImageResource(Player.avatar(avIdx));
                }
                if (badge != null) {
                    badge.setVisibility(View.VISIBLE);
                    badge.setBackgroundResource(voted ? R.drawable.bg_panel_72 : R.drawable.bg_panel_73);
                }
                if (check != null) check.setVisibility(voted ? View.VISIBLE : View.GONE);
                if (i == 4) setDotsVisibility(view, voted ? View.GONE : View.VISIBLE);
            } else {
                if (av != null) av.setVisibility(View.GONE);
                if (badge != null) badge.setVisibility(View.GONE);
                if (check != null) check.setVisibility(View.GONE);
                if (i == 4) setDotsVisibility(view, View.GONE);
            }
        }
    }

    private static void setDotsVisibility(DesignLayout view, int visibility) {
        int[] dots = {R.id.sent_dot_4a, R.id.sent_dot_4b, R.id.sent_dot_4c};
        for (int id : dots) {
            View dot = view.findViewById(id);
            if (dot != null) dot.setVisibility(visibility);
        }
    }

    /** Mengisi hasil Suara Seri atau Voting Dilewati dari metadata lastVote server. */
    static void bindVoteOutcome(DesignLayout view, JSONObject game,
                                Map<String, JSONObject> membersById, boolean isTie) {
        JSONObject last = game == null ? null : game.optJSONObject("lastVote");
        if (last == null) return;
        if (isTie) {
            JSONArray tied = last.optJSONArray("tiedIds");
            if (tied != null && tied.length() >= 2) {
                String leftId = tied.optString(0);
                String rightId = tied.optString(1);
                JSONObject leftM = membersById.get(leftId);
                JSONObject rightM = membersById.get(rightId);
                ImageView leftAv = view.findViewById(R.id.ikan_kiri);
                ImageView rightAv = view.findViewById(R.id.ikan_kanan);
                if (leftAv != null && leftM != null) {
                    leftAv.setImageResource(Player.avatar(Math.floorMod(leftM.optInt("avatar", 0), 6)));
                }
                if (rightAv != null && rightM != null) {
                    rightAv.setImageResource(Player.avatar(Math.floorMod(rightM.optInt("avatar", 3), 6)));
                }
                String leftName = leftM == null ? "Pemain" : leftM.optString("name", "Pemain");
                String rightName = rightM == null ? "Pemain" : rightM.optString("name", "Pemain");
                setText(view, R.id.hasil_voting,
                        leftName + " dan " + rightName + " imbang. Tidak ada pemain yang keluar.");
            } else {
                setText(view, R.id.hasil_voting, "Suara seri. Tidak ada pemain yang keluar.");
            }
        } else {
            int skips = last.optInt("skipCount", 0);
            int voters = last.optInt("voterCount", 0);
            if (skips > 0 && voters > 0) {
                setText(view, R.id.hasil_voting,
                        skips + " dari " + voters + " pemain memilih melewati voting. Ronde berlanjut.");
            } else {
                setText(view, R.id.hasil_voting, "Mayoritas melewati voting. Ronde berlanjut.");
            }
        }
    }

    static String modeLabel(Context context, String mode) {
        if (mode == null) return context.getString(R.string.mode_classic);
        switch (mode) {
            case "infection": return context.getString(R.string.mode_infection);
            case "freeze": return context.getString(R.string.mode_freeze_tag);
            case "closing": return context.getString(R.string.mode_closing_net);
            case "battle": return context.getString(R.string.mode_battle_royale);
            case "vip": return context.getString(R.string.mode_vip_escort);
            case "blackout": return context.getString(R.string.mode_blackout);
            case "impostor": return context.getString(R.string.impostor);
            default: return context.getString(R.string.mode_classic);
        }
    }

    static String reasonLabel(String reason) {
        if (reason == null) return "Ronde selesai.";
        switch (reason) {
            case "timeout": return "Masih ada pemain bertahan saat waktu habis.";
            case "hunters_out": return "Tidak ada Hunter yang tersisa di arena.";
            case "runners_out": return "Semua Runner kena tag atau keluar zona.";
            case "vip_out": return "VIP tertangkap sebelum waktu habis.";
            case "voted": return "Impostor dikeluarkan lewat voting.";
            case "impostor_out": return "Impostor tereliminasi dari zona.";
            case "three_tags": return "Tiga Kru kena tag sebelum misi selesai.";
            case "crew_out": return "Tidak ada Kru aktif yang tersisa.";
            case "tasks": return "Kru menyelesaikan semua misi tim.";
            default: return "Ronde selesai.";
        }
    }

    static String formatMmSs(long ms) {
        long seconds = Math.max(0L, (ms + 999L) / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60L, seconds % 60L);
    }

    private static void setText(DesignLayout view, int id, CharSequence text) {
        TextView tv = view.findViewById(id);
        if (tv != null && text != null && !text.toString().contentEquals(tv.getText())) {
            tv.setText(text);
        }
    }
}
