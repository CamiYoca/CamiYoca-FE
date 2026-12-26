package com.camiyoca.app.live;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.mission.MissionType;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Only server snapshots decide roles, available targets, scoring and results. */
public final class LiveGameView extends LinearLayout {
    private final Consumer<JSONObject> send;
    private final Runnable rematch, leave;
    private final LiveMapView map;
    private final FrameLayout mapSlot;
    private final Map<String, JSONObject> members = new HashMap<>();
    private final TextView heading, timer, status, info;
    private final LinearLayout controls;
    private final Button exit;
    private LiveMission puzzle;
    private int buttonCount;
    private long now;

    public LiveGameView(Context context, LiveMapView map, Consumer<JSONObject> sendAction,
                        Runnable rematch, Runnable leave) {
        super(context);
        this.map = map;
        this.send = sendAction;
        this.rematch = rematch;
        this.leave = leave;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(16), dp(8), dp(16), dp(24));
        heading = label(22, R.color.ink);
        heading.setAccessibilityHeading(true);
        timer = label(32, R.color.primary);
        timer.setFontFeatureSettings("tnum");
        status = label(16, R.color.ink);
        mapSlot = new FrameLayout(context);
        addView(mapSlot, LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        info = label(15, R.color.ink_soft);
        controls = new LinearLayout(context);
        controls.setOrientation(VERTICAL);
        addView(controls, LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        exit = button(this, false);
        exit.setOnClickListener(v -> leave.run());
    }

    public void render(JSONObject room, String userId, Location location) {
        JSONObject game = room.optJSONObject("game");
        if (game == null) return;
        JSONObject self = game.optJSONObject("self");
        JSONArray players = game.optJSONArray("players");
        JSONArray seats = room.optJSONArray("members");
        if (self == null || players == null || seats == null) return;
        members.clear();
        for (int i = 0; i < seats.length(); i++) {
            JSONObject member = seats.optJSONObject(i);
            members.put(member.optString("id"), member);
        }
        now = game.optLong("now");
        String state = "";
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (userId.equals(p.optString("id"))) state = p.optString("status");
        }
        JSONObject result = game.optJSONObject("result");
        JSONObject meeting = game.optJSONObject("meeting");
        JSONObject mission = game.optJSONObject("mission");
        boolean draw = now < game.optLong("startsAt");
        boolean watching = state.equals("out") || state.equals("left");
        boolean inArena = result == null && meeting == null && !watching && !draw;
        buttonCount = 0;
        String remaining = until(game.optLong("endsAt"));
        if (puzzle != null) {
            if (!inArena || mission == null || mission.optInt("missionId") != puzzle.id
                    || !self.isNull("outsideSince")) closePuzzle();
            else puzzle.updateTime(remaining);
        }
        mapSlot.setVisibility(inArena ? VISIBLE : GONE);
        if (inArena) {
            map.setOnPickCenter(null);
            map.attachTo(mapSlot, 260);
        }
        exit.setText(result == null ? "Keluar dari ronde" : "Kembali ke beranda");
        status.setTextColor(getContext().getColor(R.color.ink));
        timer.setVisibility(result == null ? VISIBLE : GONE);

        String role = self.optString("role");
        heading.setText("Kamu " + roleLabel(role));
        timer.setText(remaining);
        if (result != null) {
            results(players, result, userId);
        } else if (draw) {
            timer.setText(until(game.optLong("startsAt")));
            status.setText("Ronde segera dimulai");
            info.setText("Tetap di dalam zona dan pastikan GPS aktif.");
        } else if (watching) {
            heading.setText(state.equals("out") ? "Kamu tereliminasi" : "Kamu keluar dari ronde");
            status.setText("Menunggu hasil ronde");
            info.setText(roster(players, false));
        } else if (meeting != null) {
            vote(meeting, players, userId, state);
        } else {
            map.renderMatch(game, members);
            play(game, room.optJSONObject("settings"), userId, state, role, location, remaining);
        }
        if (controls.getChildCount() > buttonCount) {
            controls.removeViews(buttonCount, controls.getChildCount() - buttonCount);
        }
    }

    private void play(JSONObject game, JSONObject settings, String userId, String state,
                      String role, Location location, String remaining) {
        JSONObject self = game.optJSONObject("self");
        JSONObject zone = game.optJSONObject("zone");
        JSONObject contact = self.optJSONObject("contact");
        long hunt = game.optLong("huntAt");
        String message = now < hunt ? "Pengejaran mulai dalam " + until(hunt)
                : "Tag kamu  " + self.optInt("tags");
        if (state.equals("ghost")) message = "Kamu jadi arwah. Lanjutkan misi kru.";
        if (state.equals("frozen")) message = "Kamu membeku. Tunggu bantuan Runner.";
        if (self.optBoolean("visible")) message = "Posisimu terlihat di Radar Hunter!";
        if (contact != null) message = "Tetap dekat " + name(contact.optString("targetId"))
                + "  ·  " + until(contact.optLong("since") + 2000);
        if (location == null || self.optLong("gpsDeadline") - now < 20000) {
            message = "Periksa GPS. Batas waktu " + until(self.optLong("gpsDeadline"));
            status.setTextColor(getContext().getColor(R.color.danger));
        }
        if (!self.isNull("outsideSince")) {
            message = "Kembali ke zona dalam " + until(self.optLong("outsideSince") + 10000);
            status.setTextColor(getContext().getColor(R.color.danger));
        }
        status.setText(message);
        StringBuilder notes = new StringBuilder("Zona ").append(Math.round(zone.optDouble("radius")))
                .append(" m").append(zone.optBoolean("moving") ? " · Menyusut" : "")
                .append("\nPusat zona ").append(LiveArena.direction(location, zone));
        if (location != null) notes.append("\nTitik biru = kamu · GPS ±")
                .append(Math.round(location.getAccuracy())).append(" m");
        if (self.has("radarReadyAt")) {
            if (self.optLong("radarReadyAt") <= now) action("Aktifkan Radar", () -> send("radar", null));
            else notes.append("\nRadar siap dalam ").append(until(self.optLong("radarReadyAt")));
            if (!self.isNull("radarUntil")) {
                JSONArray pins = game.optJSONArray("radar");
                notes.append("\nRadar aktif ").append(until(self.optLong("radarUntil")));
                for (int i = 0; i < pins.length(); i++) {
                    JSONObject pin = pins.optJSONObject(i);
                    notes.append("\n").append(i + 1).append(". ").append(name(pin.optString("id")))
                            .append(" · ").append(LiveArena.direction(location, pin));
                }
            }
        }

        if (game.has("tasks")) {
            impostor(game, role, state, location, remaining, notes);
        }
        boolean hunter = role.equals("hunter") || role.equals("impostor");
        boolean thaw = role.equals("runner") && "freeze".equals(settings.optString("mode"));
        if ((hunter || thaw) && now >= hunt && state.equals("active") && contact == null) {
            if (now < self.optLong("tagReadyAt")) {
                notes.append("\nTag siap dalam ").append(until(self.optLong("tagReadyAt")));
            } else {
                notes.append("\nJarak ").append(settings.optString("tagDistance"))
                        .append(" m selama 2 detik");
                targets(game.optJSONArray("players"), userId, thaw ? "frozen" : "active",
                        thaw ? "Cairkan " : "Tag ", thaw ? "thaw" : "tag");
            }
        }
        info.setText(notes);
    }

    private void impostor(JSONObject game, String role, String state, Location location,
                          String remaining, StringBuilder notes) {
        JSONObject tasks = game.optJSONObject("tasks");
        notes.append("\nMisi kru  ").append(tasks.optInt("done")).append("/").append(tasks.optInt("total"));
        JSONObject last = game.optJSONObject("lastVote");
        if (last != null && now - last.optLong("at") < 15000) {
            switch (last.optString("outcome")) {
                case "ejected":
                    notes.append("\n").append(name(last.optString("targetId"))).append(" dikeluarkan.");
                    break;
                case "tie": notes.append("\nVoting seri."); break;
                default: notes.append("\nVoting dilewati.");
            }
        }
        JSONArray victims = game.optJSONArray("reportable");
        for (int i = 0; i < victims.length(); i++) {
            String id = victims.optString(i);
            action("Laporkan kejadian " + name(id), () -> send("report", id));
        }
        JSONObject mission = game.optJSONObject("mission");
        if (mission == null) return;
        int id = mission.optInt("missionId");
        if (id < 1 || id > MissionType.values().length) return;
        String label = getContext().getString(MissionType.values()[id - 1].label);
        notes.append("\nM · ").append(label).append("\n").append(LiveArena.direction(location, mission));
        if (location == null || location.distanceTo(LiveArena.point(mission)) > 5) {
            notes.append(" · Dekati hingga 5 m");
            return;
        }
        action("Mulai misi", () -> {
            if (puzzle != null) return;
            LiveMission current = new LiveMission(getContext(), id, role, state, remaining,
                    () -> send("mission", id));
            puzzle = current;
            current.setOnDismissListener(dialog -> {
                if (puzzle == current) puzzle = null;
            });
            current.show();
        });
    }

    private void vote(JSONObject meeting, JSONArray players, String userId, String state) {
        heading.setText("Rapat kru");
        timer.setText(until(meeting.optLong("until")));
        status.setText(name(meeting.optString("victimId")) + " terkena tag.");
        if (!state.equals("active")) info.setText("Arwah tidak bisa memilih.");
        else if (meeting.optBoolean("voted")) info.setText("Suaramu tercatat. Tunggu hasil voting.");
        else {
            info.setText("Siapa Impostor? Pilihanmu langsung dikirim.");
            targets(players, userId, "active", "Pilih ", "vote");
            action("Lewati voting", () -> send("vote", JSONObject.NULL));
        }
    }

    private void targets(JSONArray players, String userId, String state, String prefix, String type) {
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            String id = p.optString("id");
            if (userId.equals(id) || !state.equals(p.optString("status"))) continue;
            action(prefix + name(id), id, () -> send(type, id));
        }
    }

    private void results(JSONArray players, JSONObject result, String userId) {
        JSONArray winners = result.optJSONArray("winners");
        boolean won = false;
        for (int i = 0; i < winners.length(); i++) won |= userId.equals(winners.optString(i));
        heading.setText(won ? "Kamu menang!" : "Ronde selesai");
        status.setText(roleLabel(result.optString("team")) + " menang");
        info.setText(resultReason(result.optString("reason")) + "\n\n" + roster(players, true));
        action("Main lagi", rematch);
    }

    private String resultReason(String reason) {
        switch (reason) {
            case "timeout": return "Waktu ronde habis.";
            case "hunters_out": return "Tidak ada Hunter aktif.";
            case "runners_out": return "Tidak ada Runner aktif.";
            case "vip_out": return "VIP tereliminasi.";
            case "voted": return "Impostor dikeluarkan lewat voting.";
            case "impostor_out": return "Impostor tereliminasi.";
            case "three_tags": return "Impostor berhasil melakukan tiga tag.";
            case "crew_out": return "Tidak ada kru aktif.";
            case "tasks": return "Semua misi kru selesai.";
            default: return "Ronde selesai.";
        }
    }

    private String roster(JSONArray players, boolean ended) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (i > 0) text.append("\n");
            text.append(name(p.optString("id"))).append(" · ");
            if (ended) {
                text.append(roleLabel(p.optString("role"))).append(" · ").append(p.optInt("tags")).append(" tag");
            } else {
                switch (p.optString("status")) {
                    case "active": text.append("Aktif"); break;
                    case "frozen": text.append("Beku"); break;
                    case "ghost": text.append("Arwah"); break;
                    default: text.append("Keluar");
                }
            }
        }
        return text.toString();
    }

    private String name(String id) {
        JSONObject member = members.get(id);
        return member == null ? "Pemain" : member.optString("name");
    }

    private static String roleLabel(String role) {
        switch (role) {
            case "crew": return "Kru";
            case "hunter": return "Hunter";
            case "runner": return "Runner";
            case "vip": return "VIP";
            case "impostor": return "Impostor";
            default: return role;
        }
    }

    private String until(long deadline) {
        long seconds = Math.max(0, (deadline - now + 999) / 1000);
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private void send(String type, Object target) {
        try {
            JSONObject body = new JSONObject().put("type", type);
            if (target != null) body.put(type.equals("mission") ? "missionId" : "targetId", target);
            send.accept(body);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView label(int size, int color) {
        TextView label = new TextView(getContext());
        label.setTextColor(getContext().getColor(color));
        label.setTextSize(size);
        label.setGravity(Gravity.CENTER);
        label.setTypeface(getResources().getFont(size >= 22 ? R.font.nunito_sans_black : R.font.nunito_sans_bold));
        label.setPadding(0, dp(3), 0, dp(3));
        addView(label, LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        return label;
    }

    // Preserve focus and pressed state while timer and GPS updates arrive.
    private void action(String label, Runnable listener) {
        action(label, null, listener);
    }

    private void action(String label, String target, Runnable listener) {
        Button b = (Button) controls.getChildAt(buttonCount++);
        if (b == null) b = button(controls, true);
        if (!label.contentEquals(b.getText()) || !java.util.Objects.equals(target, b.getTag())) {
            b.cancelPendingInputEvents();
            b.setPressed(false);
            b.setTag(target);
            b.setText(label);
            JSONObject member = members.get(target);
            android.graphics.drawable.Drawable avatar = null;
            if (member != null) {
                avatar = getContext().getDrawable(Player.avatar(member.optInt("avatar")));
                avatar.setBounds(0, 0, dp(34), dp(34));
            }
            b.setCompoundDrawablesRelative(avatar, null, null, null);
        }
        b.setOnClickListener(v -> listener.run());
    }

    private Button button(LinearLayout parent, boolean primary) {
        Button b = new Button(getContext());
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setMinHeight(dp(52));
        b.setTypeface(getResources().getFont(R.font.nunito_sans_extrabold));
        b.setTextColor(primary ? 0xffffffff : getContext().getColor(R.color.ink));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(primary ? 0xff1757e2 : 0xffeaf1ff);
        fill.setCornerRadius(dp(16));
        b.setBackgroundTintList(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4459adff), fill, null));
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        parent.addView(b, lp);
        return b;
    }

    private void closePuzzle() {
        if (puzzle != null) puzzle.dismiss();
        puzzle = null;
    }

    @Override
    protected void onDetachedFromWindow() {
        closePuzzle();
        super.onDetachedFromWindow();
    }
}
