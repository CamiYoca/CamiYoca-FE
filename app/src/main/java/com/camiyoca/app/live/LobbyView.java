package com.camiyoca.app.live;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.TagRange;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class LobbyView extends LinearLayout {
    private final Room room;
    private final boolean impostor;
    private final LiveMapView map;
    private final Consumer<JSONObject> create;
    private final BiConsumer<String, JSONObject> submit;
    private final Runnable leave;
    private String previous;
    private int radius = 100;
    private boolean settingUp;
    private Double pickedLat, pickedLng;
    private Location lastFix;

    LobbyView(Context context, Room room, boolean impostor, LiveMapView map,
              Consumer<JSONObject> create, BiConsumer<String, JSONObject> submit, Runnable leave) {
        super(context);
        this.room = room;
        this.impostor = impostor;
        this.map = map;
        this.create = create;
        this.submit = submit;
        this.leave = leave;
        setOrientation(VERTICAL);
        setPadding(dp(20), dp(12), dp(20), dp(24));
    }

    private String mode() {
        if (impostor) return "impostor";
        switch (room.mode) {
            case CLASSIC: return "classic";
            case INFECTION: return "infection";
            case FREEZE_TAG: return "freeze";
            case CLOSING_NET: return "closing";
            case BATTLE_ROYALE: return "battle";
            case VIP_ESCORT: return "vip";
            case BLACKOUT: return "blackout";
            default: throw new IllegalStateException();
        }
    }

    void updateLocation(Location fix) {
        lastFix = fix;
        if (!settingUp || fix == null) return;
        if (pickedLat == null || pickedLng == null) {
            map.renderZone(fix.getLatitude(), fix.getLongitude(), radius, true, false);
        }
    }

    void setup() {
        settingUp = true;
        previous = null;
        map.detach();
        removeAllViews();
        label("Atur zona", 28, R.color.ink);
        label(impostor ? "Impostor   ·   6 pemain" : getContext().getString(room.mode.label), 18, R.color.primary);

        FrameLayout mapSlot = new FrameLayout(getContext());
        addView(mapSlot, new LayoutParams(-1, -2));
        map.setOnPickCenter((lat, lng) -> {
            pickedLat = lat;
            pickedLng = lng;
            map.renderZone(lat, lng, radius, true, false);
        });
        map.attachTo(mapSlot, 250);
        if (pickedLat != null && pickedLng != null) {
            map.renderZone(pickedLat, pickedLng, radius, true, true);
        } else if (lastFix != null) {
            map.renderZone(lastFix.getLatitude(), lastFix.getLongitude(), radius, true, true);
        }

        label("Ketuk peta untuk menggeser pusat zona, atau gunakan posisi GPS kamu saat ini.", 15, R.color.ink_soft);
        label("Pilih radius", 16, R.color.ink_soft);
        LinearLayout sizes = new LinearLayout(getContext());
        addView(sizes);
        for (int meters : new int[]{50, 75, 100}) {
            Button option = button(meters + " m", radius == meters, () -> {
                radius = meters;
                setup();
            });
            LinearLayout.LayoutParams params = new LayoutParams(0, dp(52), 1);
            params.setMargins(0, dp(4), dp(6), dp(12));
            sizes.addView(option, params);
        }
        if (pickedLat != null && pickedLng != null && lastFix != null) {
            action("Pusatkan ke GPS saya", false, () -> {
                pickedLat = null;
                pickedLng = null;
                map.renderZone(lastFix.getLatitude(), lastFix.getLongitude(), radius, true, true);
                setup();
            });
        }
        label("Pilih area terbuka yang aman dan jauh dari lalu lintas. Akurasi GPS dapat memengaruhi jarak tag.", 15, R.color.ink_soft);
        action("Buka lobi", true, () -> {
            Map<String, Object> payload = new HashMap<>();
            payload.put("mode", mode());
            payload.put("radius", radius);
            payload.put("swap", !impostor && room.swapRoles);
            payload.put("tagDistance", impostor || room.tagRange == TagRange.FAR ? 2
                    : room.tagRange == TagRange.MID ? 1 : 0.3);
            if (pickedLat != null && pickedLng != null) {
                payload.put("lat", pickedLat);
                payload.put("lng", pickedLng);
            }
            create.accept(new JSONObject(payload));
        });
        action("Kembali", false, leave);
    }

    void render(JSONObject snapshot, String user) {
        settingUp = false;
        String signature = snapshot.toString();
        if (signature.equals(previous)) return;
        previous = signature;
        map.setOnPickCenter(null);
        map.detach();
        removeAllViews();
        String code = snapshot.optString("code");
        String hostId = snapshot.optString("hostId");
        boolean host = user.equals(hostId);
        JSONObject settings = snapshot.optJSONObject("settings");
        JSONArray players = snapshot.optJSONArray("members");
        String mode = settings.optString("mode");
        int min = mode.equals("impostor") ? 6 : 2;
        boolean ready = players.length() >= min, mine = false;
        label("Kode room", 15, R.color.ink_soft);
        label(code, 34, R.color.primary).setLetterSpacing(0.16f);
        label(modeName(mode) + "   ·   " + settings.optInt("radius") + " m   ·   Tag "
                + settings.optString("tagDistance") + " m", 17, R.color.ink);

        FrameLayout mapSlot = new FrameLayout(getContext());
        addView(mapSlot, new LayoutParams(-1, -2));
        map.attachTo(mapSlot, 190);
        map.renderZone(settings.optDouble("lat"), settings.optDouble("lng"),
                settings.optDouble("radius", 100), true, true);

        action("Undang lewat QR atau kode", false, () -> invite(code));
        label("Pemain   " + players.length() + "/6", 19, R.color.ink);
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            String id = p.optString("id");
            boolean me = id.equals(user);
            boolean confirmed = p.optBoolean("ready");
            ready &= confirmed;
            if (me) mine = confirmed;
            String name = p.optString("name");
            TextView row = label(name + (me ? " (kamu)" : "") + "   ·   "
                    + (hostId.equals(id) ? "Host" : confirmed ? "Siap" : "Menunggu"),
                    16, confirmed ? R.color.success : R.color.ink_soft);
            android.graphics.drawable.Drawable icon = getContext().getDrawable(Player.avatar(p.optInt("avatar")));
            icon.setBounds(0, 0, dp(38), dp(38));
            row.setCompoundDrawables(icon, null, null, null);
            row.setCompoundDrawablePadding(dp(10));
            if (host && !me) {
                row.setOnClickListener(v -> new AlertDialog.Builder(getContext())
                        .setTitle("Keluarkan " + name + "?").setNegativeButton("Batal", null)
                        .setPositiveButton("Keluarkan", (d, w) -> submit.accept("kick",
                                new JSONObject(Collections.singletonMap("targetId", id)))).show());
            }
        }
        if (players.length() < min) label("Perlu minimal " + min + " pemain untuk mulai.", 15, R.color.ink_soft);
        if (host) {
            if (players.length() > 1) label("Ketuk nama pemain untuk mengeluarkannya.", 14, R.color.ink_soft);
            Button start = action(ready ? "Mulai ronde" : "Menunggu pemain siap", true, () -> submit.accept("start", null));
            start.setEnabled(ready);
            if (!ready) start.setAlpha(0.55f);
        } else {
            label("Tetap buka aplikasi. Saat ronde dimulai, lokasi GPS dikirim ke server untuk menghitung jarak dan zona.", 15, R.color.ink_soft);
            final boolean next = !mine;
            action(mine ? "Batalkan siap" : "Saya siap", true, () ->
                    submit.accept("ready", new JSONObject(Collections.singletonMap("ready", next))));
        }
        action("Keluar dari room", false, leave);
    }

    private String modeName(String value) {
        switch (value) {
            case "freeze": return "Freeze Tag";
            case "closing": return "Closing Net";
            case "battle": return "Battle Royale";
            case "vip": return "VIP Escort";
            default: return Character.toUpperCase(value.charAt(0)) + value.substring(1);
        }
    }

    private void invite(String code) {
        ImageView qr = new ImageView(getContext());
        qr.setContentDescription("QR room " + code);
        try {
            int size = 512;
            var matrix = new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, size, size);
            int[] pixels = new int[size * size];
            for (int i = 0; i < pixels.length; i++)
                pixels[i] = matrix.get(i % size, i / size) ? Color.BLACK : Color.WHITE;
            qr.setImageBitmap(Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888));
            qr.setAdjustViewBounds(true);
            qr.setMaxHeight(dp(280));
        } catch (com.google.zxing.WriterException ignored) {
            qr.setVisibility(GONE);
        }
        new AlertDialog.Builder(getContext()).setTitle("Room " + code).setView(qr)
                .setPositiveButton("Bagikan kode", (d, w) -> {
                    Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "Gabung di CamiYoca dengan kode " + code);
                    getContext().startActivity(Intent.createChooser(share, "Undang teman"));
                }).setNegativeButton("Tutup", null).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTypeface(getResources().getFont(size >= 19 ? R.font.nunito_sans_black : R.font.nunito_sans_semibold));
        view.setTextColor(getContext().getColor(color));
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(0, dp(7), 0, dp(7));
        addView(view, new LayoutParams(-1, -2));
        return view;
    }

    private Button button(String title, boolean primary, Runnable click) {
        Button button = new Button(getContext());
        button.setText(title);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTypeface(getResources().getFont(R.font.nunito_sans_extrabold));
        button.setTextColor(primary ? Color.WHITE : getContext().getColor(R.color.primary));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(primary ? getContext().getColor(R.color.primary) : 0xffe4edff);
        button.setBackgroundTintList(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x221757e2), bg, null));
        button.setOnClickListener(v -> click.run());
        return button;
    }

    private Button action(String title, boolean primary, Runnable click) {
        Button button = button(title, primary, click);
        LayoutParams params = new LayoutParams(-1, -2);
        params.topMargin = dp(10);
        button.setMinHeight(dp(52));
        addView(button, params);
        return button;
    }
}
