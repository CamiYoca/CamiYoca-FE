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
import com.camiyoca.app.game.RoomCode;

import org.json.JSONObject;

import java.util.Map;

/** Sinkronisasi lobi, GPS, dan aksi ronde secara real-time melalui WebSocket. */
public final class LiveActivity extends AppCompatActivity implements LocationListener, RoomSocket.Listener {
    private static final long GPS_INTERVAL_MS = 1_000L;
    private static final long GPS_MIN_GAP_MS = 900L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable gpsTick = this::pushGps;
    private final Runnable retrySync = this::syncState;
    private final RoomSync sync = new RoomSync();
    private RoomSocket socket;
    private LiveMapView mapView;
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
                if (mapView != null) mapView.setLocationPermissionGranted(precise());
                if (precise()) listen();
                else status.setText("Izinkan lokasi presisi di pengaturan aplikasi untuk bermain.");
            });

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Account account = ((CamiYocaApp) getApplication()).session().account();
        if (account == null) { finish(); return; }
        userId = account.id;
        gps = getSystemService(LocationManager.class);
        socket = new RoomSocket(this);
        mapView = new LiveMapView(this);
        mapView.dispatchCreate(saved);
        mapView.setLocationPermissionGranted(precise());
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
        status.setText("Menghubungkan ke server…");
        layout.addView(status);
        scroll = new ScrollView(this);
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);
        lobby = new LobbyView(this, ((CamiYocaApp) getApplication()).room(),
                getIntent().getBooleanExtra("impostor", false), mapView,
                this::create, this::submit, this::back);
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
        boolean any = false;
        if (gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_INTERVAL_MS, 0, this);
            any = true;
        }
        if (gps.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            gps.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, GPS_INTERVAL_MS, 0, this);
            any = true;
        }
        Location cached = gps.getLastKnownLocation(LocationManager.GPS_PROVIDER);
        if (cached == null && gps.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            cached = gps.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
        }
        if (cached != null && fix == null && lobby != null) {
            lobby.updateLocation(cached);
        }
        if (!any) status.setText("Aktifkan GPS lalu kembali ke aplikasi.");
    }

    @Override public void onLocationChanged(Location location) {
        if (fix != null
                && LocationManager.GPS_PROVIDER.equals(fix.getProvider())
                && !LocationManager.GPS_PROVIDER.equals(location.getProvider())
                && SystemClock.elapsedRealtimeNanos() - fix.getElapsedRealtimeNanos() < 3_000_000_000L) {
            return;
        }
        fix = location;
        if (lobby != null) lobby.updateLocation(location);
        if (state == null && !checking && !busy && socket.isConnected()) {
            status.setText(gpsLabel());
        }
        pushGps();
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
        if (mapView != null) {
            mapView.setLocationPermissionGranted(precise());
            mapView.dispatchStart();
        }
        started = true;
        sync.invalidate();
        sync.resetCadence();
        listen();
        status.setText("Menghubungkan ke server…");
        socket.start();
    }

    @Override protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.dispatchResume();
    }

    @Override protected void onPause() {
        if (mapView != null) mapView.dispatchPause();
        super.onPause();
    }

    @Override protected void onStop() {
        started = false;
        busy = false;
        launching = false;
        sync.invalidate();
        queued = null;
        handler.removeCallbacks(gpsTick);
        handler.removeCallbacks(retrySync);
        if (socket != null) socket.stop();
        if (gps != null) gps.removeUpdates(this);
        if (mapView != null) mapView.dispatchStop();
        fix = null;
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (mapView != null) mapView.dispatchDestroy();
        super.onDestroy();
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.dispatchLowMemory();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.dispatchSaveInstanceState(outState);
    }

    private boolean ended() {
        return state != null && state.optJSONObject("game") != null && !state.optJSONObject("game").isNull("result");
    }

    private boolean tracking() {
        if (state == null || ended()) return false;
        JSONObject round = state.optJSONObject("game");
        return round != null && !round.optJSONObject("self").isNull("gpsDeadline");
    }

    private void scheduleGpsTick() {
        handler.removeCallbacks(gpsTick);
        if (started && socket.isConnected() && tracking()) {
            handler.postDelayed(gpsTick, GPS_INTERVAL_MS);
        }
    }

    private void pushGps() {
        if (!started || busy || leaving || isFinishing() || !socket.isConnected()) return;
        if (!tracking()) return;
        long now = SystemClock.elapsedRealtime();
        if (sync.shouldSendLocationAt(true, fresh(), now, GPS_MIN_GAP_MS)) {
            sync.markLocationSent(now);
            send("action", new JSONObject(Map.of(
                    "type", "location",
                    "lat", fix.getLatitude(),
                    "lng", fix.getLongitude())));
        } else {
            scheduleGpsTick();
        }
    }

    private void syncState() {
        if (!started || busy || isDestroyed() || isFinishing() || !socket.isConnected()) return;
        handler.removeCallbacks(retrySync);
        if (leaving) {
            send("leave", null);
        } else if (checking || code == null) {
            send("current", null);
        } else if (!ended()) {
            send("get", null);
        } else {
            status.setText("Ronde selesai");
        }
    }

    @Override public void onConnected() {
        if (!started || isDestroyed() || isFinishing()) return;
        handler.removeCallbacks(retrySync);
        sync.invalidate();
        sync.resetCadence();
        busy = false;
        launching = false;
        syncState();
    }

    @Override public void onDisconnected(String message) {
        if (isDestroyed() || isFinishing()) return;
        sync.invalidate();
        busy = false;
        launching = false;
        handler.removeCallbacks(gpsTick);
        handler.removeCallbacks(retrySync);
        if (!ended()) status.setText(message);
    }

    @Override public void onState(JSONObject snapshot) {
        if (!started || isDestroyed() || isFinishing() || leaving) return;
        String incoming = snapshot.optString("code");
        if (launching && code != null && !code.equals(incoming)) return;
        handler.removeCallbacks(retrySync);
        applySnapshot(snapshot);
    }

    @Override public void onKicked(String message) {
        if (isDestroyed() || isFinishing()) return;
        toast(message);
        closeRoom();
    }

    @Override public void onClosed(String message) {
        if (isDestroyed() || isFinishing()) return;
        toast(message);
        closeRoom();
    }

    @Override public void onFatalError(int statusCode, String message) {
        if (isDestroyed() || isFinishing()) return;
        toast(message);
        closeRoom();
    }

    private void applySnapshot(JSONObject snapshot) {
        checking = false;
        if (started) sync.receivedSnapshot();
        state = snapshot;
        code = snapshot.optString("code");
        getSharedPreferences("room", MODE_PRIVATE).edit().putString(userId, code).apply();
        render();
        scheduleGpsTick();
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
        if (!socket.isConnected()) {
            toast("Menunggu koneksi server…");
            return;
        }
        try {
            if (!settings.has("lat") || !settings.has("lng")) {
                settings.put("lat", fix.getLatitude()).put("lng", fix.getLongitude());
            }
        } catch (org.json.JSONException invalid) {
            toast("Lokasi GPS belum valid.");
            return;
        }
        send("create", settings);
    }

    private void submit(String operation, JSONObject body) {
        if (leaving || launching || queued != null || !started) return;
        if ((operation.equals("start") || (operation.equals("ready") && body.optBoolean("ready"))) && !canPlay()) return;
        if (!socket.isConnected()) {
            toast("Koneksi terputus. Menghubungkan ulang…");
            return;
        }
        if (busy) {
            queued = () -> submit(operation, body);
            return;
        }
        send(operation, body);
    }

    private void send(String operation, JSONObject body) {
        handler.removeCallbacks(gpsTick);
        busy = true;
        launching = operation.equals("join") || operation.equals("create") || operation.equals("rematch");
        if (launching) status.setText("Menghubungkan ke room…");

        String event;
        JSONObject payload;
        switch (operation) {
            case "current":
                event = "room:current";
                payload = null;
                break;
            case "create":
                event = "room:create";
                payload = body;
                break;
            case "join":
                event = "room:join";
                payload = RoomSocket.wrap(code, null, null);
                break;
            case "get":
                event = "room:get";
                payload = RoomSocket.wrap(code, null, null);
                break;
            case "ready":
                event = "room:ready";
                payload = RoomSocket.wrap(code, "ready", body.optBoolean("ready"));
                break;
            case "settings":
                event = "room:settings";
                payload = RoomSocket.wrap(code, "settings", body);
                break;
            case "kick":
                event = "room:kick";
                payload = RoomSocket.wrap(code, "targetId", body.optString("targetId"));
                break;
            case "start":
                event = "room:start";
                payload = RoomSocket.wrap(code, null, null);
                break;
            case "action":
                event = "room:action";
                payload = RoomSocket.wrap(code, "action", body);
                break;
            case "leave":
                event = "room:leave";
                payload = RoomSocket.wrap(code, null, null);
                break;
            case "rematch":
                event = "room:rematch";
                payload = RoomSocket.wrap(code, null, null);
                break;
            default:
                busy = launching = false;
                throw new IllegalArgumentException("Operasi tidak dikenal: " + operation);
        }

        socket.call(event, payload, new RoomSocket.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if (isDestroyed() || isFinishing()) return;
                busy = launching = false;
                if (operation.equals("leave")) {
                    closeRoom();
                    return;
                }
                if (operation.equals("current") && response.isNull("code")) {
                    checking = false;
                    forget();
                    String join = RoomCode.parse(getIntent().getStringExtra("code"));
                    if (join != null) {
                        code = join;
                        send("join", null);
                    } else {
                        status.setText(gpsLabel());
                        if (lobby.getParent() == null) {
                            scroll.removeAllViews();
                            scroll.addView(lobby);
                            lobby.setup();
                        }
                    }
                } else {
                    applySnapshot(response);
                }
                drainQueue();
            }

            @Override public void onFailure(int statusCode, String message) {
                if (isDestroyed() || isFinishing()) return;
                busy = launching = false;
                failed(operation, statusCode, message);
                if (!isFinishing() && started && socket.isConnected()) {
                    scheduleGpsTick();
                }
            }
        });
    }

    private void drainQueue() {
        if (isFinishing() || busy || !started) return;
        Runnable next = queued;
        queued = null;
        if (leaving && socket.isConnected()) send("leave", null);
        else if (next != null && !ended()) next.run();
        else scheduleGpsTick();
    }

    private void failed(String operation, int statusCode, String message) {
        sync.invalidate();
        boolean exit = leaving;
        leaving = false;
        if (statusCode == 401 || statusCode == 403 || statusCode == 404 || operation.equals("join")) {
            toast(message);
            closeRoom();
            return;
        }
        if (operation.equals("leave") && statusCode == 409) {
            closeRoom();
            return;
        }
        if (operation.equals("action") && statusCode == 409) {
            toast(message);
            queued = null;
            if (started && socket.isConnected()) send("get", null);
            return;
        }
        if (operation.equals("create")) {
            toast(message);
            finish();
            return;
        }
        status.setText(message);
        if ((operation.equals("current") || operation.equals("get")) && (statusCode == 0 || statusCode >= 500)) {
            handler.removeCallbacks(retrySync);
            handler.postDelayed(retrySync, 2_000L);
        }
        if (exit || (!operation.equals("get") && !operation.equals("current") && !operation.equals("action"))) {
            toast(message);
        }
    }

    private void render() {
        status.setText(ended() ? "Ronde selesai" : gpsLabel());
        if (state.isNull("game")) {
            phase = null;
            game = null;
            if (lobby.getParent() == null) {
                if (mapView != null) {
                    mapView.detach();
                    mapView.resetCamera();
                }
                scroll.removeAllViews();
                scroll.addView(lobby);
            }
            lobby.render(state, userId);
        } else {
            if (game == null) {
                if (mapView != null) {
                    mapView.detach();
                    mapView.resetCamera();
                }
                scroll.removeAllViews();
                game = new LiveGameView(this, mapView, action -> submit("action", action),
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
                    if (!busy && socket.isConnected()) send("leave", null);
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
        if (socket != null) socket.stop();
        setResult(RESULT_OK);
        finish();
    }
}
