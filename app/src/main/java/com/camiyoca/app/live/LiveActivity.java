package com.camiyoca.app.live;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.camiyoca.app.CamiYocaApp;
import com.camiyoca.app.R;
import com.camiyoca.app.account.Account;
import com.camiyoca.app.account.OnlineAccount;
import com.camiyoca.app.game.RoomCode;

import org.json.JSONObject;
import java.util.Map;

/** Satu permintaan aktif agar balasan lama tidak menimpa aksi atau ronde baru. */
public final class LiveActivity extends AppCompatActivity implements LocationListener {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::poll;
    private final RoomSync sync = new RoomSync();
    private LocationManager gps;
    private Location fix;
    private String userId, code, phase;
    private JSONObject state;
    private boolean started, busy, checking = true, leaving, launching;
    private Runnable queued;
    private TextView status;
    private ScrollView scroll;
    private LobbyView lobby;
    private LiveGameView game;

    public static boolean hasSession(Context context, String id) {
        return context.getSharedPreferences("room", MODE_PRIVATE).contains(id);
    }

    private final ActivityResultLauncher<String[]> permission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), granted -> {
                if (precise()) listen();
                else status.setText("Izinkan lokasi presisi di pengaturan aplikasi untuk bermain.");
            });

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Account account = ((CamiYocaApp) getApplication()).session().account();
        if (account == null) { finish(); return; }
        userId = account.id;
        gps = getSystemService(LocationManager.class);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(getColor(R.color.surface));
        ViewCompat.setOnApplyWindowInsetsListener(layout, (v, insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        status = new TextView(this);
        status.setTextColor(getColor(R.color.ink_soft));
        status.setTextSize(14);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        status.setPadding(pad, pad, pad, pad / 2);
        status.setText("Memeriksa room…");
        layout.addView(status);
        scroll = new ScrollView(this);
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);
        lobby = new LobbyView(this, ((CamiYocaApp)getApplication()).room(),
                getIntent().getBooleanExtra("impostor", false), this::create, this::submit, this::back);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });
        if (!precise()) askLocation();
    }

    private boolean precise() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void askLocation() {
        permission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    @SuppressLint("MissingPermission")
    private void listen() {
        if (!started || !precise() || gps == null) return;
        if (gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
        } else status.setText("Aktifkan GPS lalu kembali ke aplikasi.");
    }

    @Override public void onLocationChanged(Location location) {
        fix = location;
        if (state == null && !checking && !busy) status.setText(gpsLabel());
    }

    private boolean fresh() {
        return fix != null && precise() && SystemClock.elapsedRealtimeNanos() - fix.getElapsedRealtimeNanos() < 5_000_000_000L;
    }

    private String gpsLabel() {
        if (!precise()) return "Aktifkan izin lokasi presisi untuk bermain.";
        if (!fresh()) return "Menunggu GPS. Pastikan lokasi aktif dan kamu berada di ruang terbuka.";
        return "GPS aktif   ·   Akurasi ±" + Math.round(fix.getAccuracy()) + " m";
    }

    @Override protected void onStart() {
        super.onStart();
        if (userId == null) return;
        started = true;
        listen();
        poll();
    }

    @Override protected void onStop() {
        started = false;
        sync.invalidate();
        queued = null;
        handler.removeCallbacks(poll);
        if (gps != null) gps.removeUpdates(this);
        fix = null;
        super.onStop();
    }

    private boolean ended() {
        return state != null && state.optJSONObject("game") != null && !state.optJSONObject("game").isNull("result");
    }

    private void poll() {
        if (!started || busy || isFinishing()) return;
        if (leaving) { send("leave", null); return; }
        if (checking) { send("current", null); return; }
        if (state == null || ended()) return;
        JSONObject round = state.optJSONObject("game");
        boolean tracking = round != null && !round.optJSONObject("self").isNull("gpsDeadline");
        if (sync.shouldSendLocation(tracking, fresh())) {
            send("action", new JSONObject(Map.of("type", "location", "lat", fix.getLatitude(), "lng", fix.getLongitude())));
        } else send("get", null);
    }

    private boolean canPlay() {
        if (!precise()) askLocation();
        if (fresh()) return true;
        status.setText(gpsLabel());
        toast(gpsLabel());
        return false;
    }

    private void create(JSONObject settings) {
        if (busy || !canPlay()) return;
        try {
            settings.put("lat", fix.getLatitude()).put("lng", fix.getLongitude());
        } catch (org.json.JSONException invalid) {
            toast("Lokasi GPS belum valid.");
            return;
        }
        send("create", settings);
    }

    private void submit(String operation, JSONObject body) {
        if (leaving || launching || queued != null || !started) return;
        if ((operation.equals("start") || (operation.equals("ready") && body.optBoolean("ready"))) && !canPlay()) return;
        if (busy) {
            queued = () -> submit(operation, body);
            return;
        }
        send(operation, body);
    }

    private void send(String operation, JSONObject body) {
        handler.removeCallbacks(poll);
        busy = true;
        launching = operation.equals("join") || operation.equals("create") || operation.equals("rematch");
        boolean read = operation.equals("get") || operation.equals("current");
        String path = "/rooms";
        if (operation.equals("current")) path += "/current";
        else if (!operation.equals("create")) path += "/" + code + (read ? "" : "/" + operation);
        if (launching) status.setText("Menghubungkan ke room…");
        OnlineAccount.request(read ? "GET" : "POST", path, body)
                .whenCompleteAsync((response, error) -> {
                    if (isDestroyed() || isFinishing()) return;
                    busy = launching = false;
                    if (error != null) failed(operation, error);
                    else if (operation.equals("leave")) closeRoom();
                    else if (operation.equals("current") && response.isNull("code")) {
                        checking = false;
                        forget();
                        String join = RoomCode.parse(getIntent().getStringExtra("code"));
                        if (join != null) {
                            code = join;
                            send("join", null);
                        } else {
                            status.setText(gpsLabel());
                            scroll.addView(lobby);
                            lobby.setup();
                        }
                    } else {
                        checking = false;
                        if (started) sync.receivedSnapshot();
                        state = response;
                        code = response.optString("code");
                        getSharedPreferences("room", MODE_PRIVATE).edit().putString(userId, code).apply();
                        render();
                    }
                    if (isFinishing() || busy || !started) return;
                    Runnable next = queued;
                    queued = null;
                    if (leaving) poll();
                    else if (next != null && error == null && !ended()) next.run();
                    if (!busy && (checking || (state != null && !ended())))
                        handler.postDelayed(poll, error != null ? 2000 : game == null ? 1500 : 850);
                }, getMainExecutor());
    }

    private void failed(String operation, Throwable error) {
        sync.invalidate();
        boolean exit = leaving;
        leaving = false;
        String message = "Koneksi terputus. Periksa jaringanmu.";
        if (error instanceof OnlineAccount.ApiException) {
            OnlineAccount.ApiException api = (OnlineAccount.ApiException)error;
            message = api.getMessage();
            if (api.status == 401 || api.status == 403 || api.status == 404 || operation.equals("join")) {
                toast(message);
                closeRoom();
                return;
            }
            if (operation.equals("leave") && api.status == 409) {
                closeRoom();
                return;
            }
            if (operation.equals("action") && api.status == 409) {
                toast(message);
                queued = null;
                if (started) send("get", null);
                return;
            }
        }
        if (operation.equals("create") || operation.equals("join")) {
            toast(message);
            finish();
            return;
        }
        status.setText(message);
        if (exit || !operation.equals("get") && !operation.equals("current") && !operation.equals("action")) toast(message);
    }

    private void render() {
        status.setText(ended() ? "Ronde selesai" : gpsLabel());
        if (state.isNull("game")) {
            phase = null;
            game = null;
            if (lobby.getParent() == null) {
                scroll.removeAllViews();
                scroll.addView(lobby);
            }
            lobby.render(state, userId);
        } else {
            if (game == null) {
                scroll.removeAllViews();
                game = new LiveGameView(this, action -> submit("action", action),
                        () -> submit("rematch", null), this::back);
                scroll.addView(game);
                scroll.scrollTo(0, 0);
            }
            String current = state.optJSONObject("game").optString("phase");
            if (!current.equals(phase)) scroll.scrollTo(0, 0);
            phase = current;
            game.render(state, userId, fresh() ? fix : null);
        }
    }

    private void back() {
        if (launching || leaving) return;
        if (state == null) { finish(); return; }
        if (ended()) { closeRoom(); return; }
        new AlertDialog.Builder(this).setTitle("Keluar dari room?")
                .setMessage("Lokasimu tidak akan dibagikan lagi.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Keluar", (dialog, which) -> {
                    leaving = true;
                    queued = null;
                    if (!busy) poll();
                }).show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void forget() {
        getSharedPreferences("room", MODE_PRIVATE).edit().remove(userId).apply();
    }

    private void closeRoom() {
        forget();
        setResult(RESULT_OK);
        finish();
    }
}
