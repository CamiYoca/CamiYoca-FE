package com.camiyoca.app.live;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IdRes;

import com.camiyoca.app.R;
import com.camiyoca.app.account.Account;
import com.camiyoca.app.account.NameForm;
import com.camiyoca.app.game.Clock;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.game.RadarTimer;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.game.RoomCode;
import com.camiyoca.app.game.TagRange;
import com.camiyoca.app.mission.MissionType;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Effects;
import com.camiyoca.app.ui.Motion;
import com.camiyoca.app.ui.RadarSweepView;
import com.camiyoca.app.ui.Screen;
import com.camiyoca.app.ui.ScreenActivity;
import com.camiyoca.app.ui.ScreenData;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pengaturan zona, lobi, dan pertandingan real-time memakai layout referensi DesignLayout
 * dengan Google Maps live dan sinkronisasi WebSocket Socket.IO.
 */
public final class LiveActivity extends ScreenActivity implements LocationListener, RoomSocket.Listener {
    private static final long GPS_INTERVAL_MS = 1_000L;
    private static final long GPS_MIN_GAP_MS = 900L;
    private static final long OUTSIDE_LIMIT_MS = 10_000L;
    private static final long ESCAPE_TOTAL_MS = 60_000L;
    private static final float BAR_WIDTH = 348f;
    private static final float HOLD_BAR_WIDTH = 310f;
    private static final float TAG_BAR_WIDTH = 346f;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable gpsTick = this::pushGps;
    private final Runnable retrySync = this::syncState;
    private final RoomSync sync = new RoomSync();
    private final Map<String, JSONObject> membersById = new HashMap<>();
    private final ScreenData data = new LiveData();

    private RoomSocket socket;
    private LiveMapView mapView;
    private LocationManager gps;
    private FusedLocationProviderClient fusedGps;
    private LocationCallback fusedCallback;
    private Location fix;
    private Room localRoom;
    private boolean impostorIntent;

    private String userId, code;
    private JSONObject state;
    private long serverOffsetMs;
    private boolean hasServerClock;

    private boolean started, busy, checking = true, leaving, launching;
    private boolean uiVisible, listeningLocation, keepAliveRunning, restoringSession;
    private boolean editingZone;
    private boolean mapNeedsRecenter = true;
    private Runnable queued;

    // Pengaturan zona host sebelum lobi terbuka (atau saat mengedit zona).
    private static final double FALLBACK_LAT = -6.1965;
    private static final double FALLBACK_LNG = 106.8294;
    private int selectedRadius = 100;
    private Double pickedLat, pickedLng;
    private boolean userPickedCenter;
    private String areaName = "";
    private String areaLookupKey = "";

    // State tampilan lokal selama ronde Impostor / rapat / voting.
    private String roleCardRoundId;
    private boolean roleCardOpened, roleCardDismissed;
    private long lastVoteSeenAt;
    private boolean meetingEntered;
    private String voteSelectedId;
    private boolean voteSkipSelected;
    private int impostorTargetIndex;
    private LiveMission puzzle;
    private TextView floatingPill;
    private TextView gpsResetPill;

    public static boolean hasSession(Context context, String id) {
        return context.getSharedPreferences("room", MODE_PRIVATE).contains(id);
    }

    private final ActivityResultLauncher<String[]> permission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), granted -> {
                if (mapView != null) mapView.setLocationPermissionGranted(precise());
                if (precise()) listen();
                else toast("Izinkan lokasi presisi di pengaturan aplikasi untuk bermain.");
            });

    @Override
    protected View createBackdrop(Bundle state) {
        mapView = new LiveMapView(this);
        mapView.dispatchCreate(state);
        mapView.setOnCameraMoved(this::positionRadarSweep);
        return mapView;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Account account = app().session().account();
        if (account == null) {
            finish();
            return;
        }
        userId = account.id;
        localRoom = app().room();
        impostorIntent = getIntent().getBooleanExtra("impostor", false);
        selectedRadius = localRoom.zone.meters();
        gps = getSystemService(LocationManager.class);
        fusedGps = LocationServices.getFusedLocationProviderClient(this);
        socket = new RoomSocket(this);
        mapView.setLocationPermissionGranted(precise());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        String joinCode = RoomCode.parse(getIntent().getStringExtra("code"));
        restoringSession = getIntent().getBooleanExtra("restore", false)
                || (joinCode == null && hasSession(this, userId));
        if (joinCode != null) {
            code = joinCode;
            show(Screen.RESUME, Motion.NONE);
        } else if (hasSession(this, userId)) {
            code = getSharedPreferences("room", MODE_PRIVATE).getString(userId, null);
            show(Screen.RESUME, Motion.NONE);
        } else {
            show(Screen.DRAW, Motion.NONE);
        }

        if (!precise()) askLocation();
    }

    @Override
    protected ScreenData data() {
        return data;
    }

    @Override
    protected boolean needsTicks(Screen screen) {
        if (state == null || state.isNull("game")) return false;
        switch (screen) {
            case HUNTER:
            case RUNNER:
            case VIP:
            case HOLD:
            case RUN:
            case HUNT:
            case WAVE:
            case HIDDEN:
            case BLIND:
            case NEAR:
            case FREE:
            case WARN:
            case HUNTER_EDGE:
            case HUNTER_OUTSIDE:
            case HUNTER_INSIDE:
            case RUNNER_EDGE:
            case RUNNER_OUTSIDE:
            case RUNNER_INSIDE:
            case THAW:
            case WATCH_END:
            case IMP_LOCK:
            case IMP_HUNT:
            case IMP_REST:
            case CREW_MAP:
            case CREW_READY:
            case SPIRIT_MAP:
            case SPIRIT_READY:
            case MEETING:
            case VOTE:
            case VOTE_SENT:
                return true;
            default:
                return false;
        }
    }

    @Override
    protected boolean isMoving() {
        Screen s = screen();
        return s == Screen.WAVE || s == Screen.WARN || s == Screen.NEAR
                || s == Screen.HUNTER_OUTSIDE || s == Screen.RUNNER_OUTSIDE;
    }

    @Override
    protected long durationOf(Screen screen) {
        // Semua batas waktu dikendalikan snapshot server, bukan timer demo lokal.
        return 0;
    }

    // Siklus hidup & GPS

    private boolean precise() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void askLocation() {
        permission.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    @SuppressLint("MissingPermission")
    private void listen() {
        if (listeningLocation || !started || !precise()) return;
        listeningLocation = true;
        boolean any = false;

        if (fusedGps != null) {
            try {
                if (fusedCallback == null) {
                    fusedCallback = new LocationCallback() {
                        @Override
                        public void onLocationResult(LocationResult result) {
                            Location latest = result == null ? null : result.getLastLocation();
                            if (latest != null) handleLocation(latest);
                        }
                    };
                }
                LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, GPS_INTERVAL_MS)
                        .setMinUpdateIntervalMillis(500L)
                        .setWaitForAccurateLocation(false)
                        .build();
                fusedGps.requestLocationUpdates(req, fusedCallback, Looper.getMainLooper());
                fusedGps.getLastLocation().addOnSuccessListener(this, cached -> {
                    if (cached != null && fix == null
                            && LocationFilter.accept(cached, null, false, SystemClock.elapsedRealtimeNanos())) {
                        fix = cached;
                        onInitialFix(cached);
                    }
                });
                any = true;
            } catch (Exception ignored) {
                // Fallback ke LocationManager GPS murni bila layanan Play tidak tersedia.
            }
        }

        if (gps != null) {
            if (gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_INTERVAL_MS, 0, this);
                any = true;
            }
            if (fix == null) {
                Location cached = gps.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (cached == null) cached = gps.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER);
                if (cached != null
                        && LocationFilter.accept(cached, null, false, SystemClock.elapsedRealtimeNanos())) {
                    fix = cached;
                    onInitialFix(cached);
                }
            }
        }
        if (!any && screen() == Screen.DRAW) {
            setText(R.id.nama_lokasi, "Aktifkan GPS");
        }
    }

    private void stopLocation() {
        if (!listeningLocation) return;
        listeningLocation = false;
        if (fusedGps != null && fusedCallback != null) {
            try {
                fusedGps.removeLocationUpdates(fusedCallback);
            } catch (Exception ignored) {
                // Abaikan jika layanan sudah dilepas.
            }
        }
        if (gps != null) gps.removeUpdates(this);
    }

    private void updateKeepAlive() {
        if (started && tracking() && precise() && !leaving && !isFinishing()) {
            if (!keepAliveRunning) keepAliveRunning = MatchKeepAliveService.start(this);
        } else {
            stopKeepAlive();
        }
    }

    private void stopKeepAlive() {
        if (!keepAliveRunning) return;
        keepAliveRunning = false;
        MatchKeepAliveService.stop(this);
    }

    private void onInitialFix(Location location) {
        if (!userPickedCenter && !editingZone) {
            pickedLat = location.getLatitude();
            pickedLng = location.getLongitude();
            lookupArea(pickedLat, pickedLng);
            mapNeedsRecenter = true;
        }
        refreshMapAndCurrentView();
    }

    @Override
    public void onLocationChanged(Location location) {
        handleLocation(location);
    }

    private void handleLocation(Location location) {
        if (!LocationFilter.accept(location, fix, tracking(), SystemClock.elapsedRealtimeNanos())) {
            return;
        }
        boolean first = fix == null;
        fix = location;
        if (first) onInitialFix(location);
        else if (uiVisible) refreshMapAndCurrentView();
        pushGps();
    }

    private boolean fresh() {
        return fix != null && precise()
                && SystemClock.elapsedRealtimeNanos() - fix.getElapsedRealtimeNanos()
                < LocationFilter.FRESH_FIX_MS * 1_000_000L;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (userId == null) return;
        if (mapView != null) {
            mapView.setLocationPermissionGranted(precise());
            mapView.dispatchStart();
        }
        boolean alreadyAlive = started && socket.isConnected();
        started = true;
        uiVisible = true;
        listen();
        if (!alreadyAlive) {
            sync.invalidate();
            sync.resetCadence();
            socket.start();
        } else {
            refreshMapAndCurrentView();
            scheduleGpsTick();
        }
        updateKeepAlive();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.dispatchResume();
    }

    @Override
    protected void onPause() {
        if (mapView != null) mapView.dispatchPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        uiVisible = false;
        if (mapView != null) mapView.dispatchStop();
        boolean stayAlive = keepAliveRunning && tracking() && !leaving
                && !isFinishing() && !isChangingConfigurations();
        if (!stayAlive) {
            started = false;
            busy = false;
            launching = false;
            sync.invalidate();
            queued = null;
            handler.removeCallbacks(gpsTick);
            handler.removeCallbacks(retrySync);
            if (socket != null) socket.stop();
            stopLocation();
            stopKeepAlive();
            closePuzzle();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        started = false;
        handler.removeCallbacks(gpsTick);
        handler.removeCallbacks(retrySync);
        if (socket != null) socket.stop();
        stopLocation();
        stopKeepAlive();
        closePuzzle();
        if (mapView != null) mapView.dispatchDestroy();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.dispatchLowMemory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.dispatchSaveInstanceState(outState);
    }

    // WebSocket & sinkronisasi

    private boolean ended() {
        return state != null && state.optJSONObject("game") != null && !state.optJSONObject("game").isNull("result");
    }

    private boolean tracking() {
        if (state == null || ended()) return false;
        JSONObject round = state.optJSONObject("game");
        return round != null && round.optJSONObject("self") != null && !round.optJSONObject("self").isNull("gpsDeadline");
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
            Map<String, Object> body = new HashMap<>();
            body.put("type", "location");
            body.put("lat", fix.getLatitude());
            body.put("lng", fix.getLongitude());
            if (fix.hasAccuracy()) body.put("accuracy", (double) fix.getAccuracy());
            send("action", new JSONObject(body));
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
        }
    }

    @Override
    public void onConnected() {
        if (!started || isDestroyed() || isFinishing()) return;
        handler.removeCallbacks(retrySync);
        sync.invalidate();
        sync.resetCadence();
        busy = false;
        launching = false;
        if (screen() == Screen.RESUME) updateResumeView(true);
        syncState();
    }

    @Override
    public void onDisconnected(String message) {
        if (isDestroyed() || isFinishing()) return;
        sync.invalidate();
        busy = false;
        launching = false;
        handler.removeCallbacks(gpsTick);
        handler.removeCallbacks(retrySync);
        if (state != null && !ended() && screen() != Screen.RESUME && !editingZone) {
            show(Screen.RESUME, Motion.FADE);
        } else if (screen() == Screen.RESUME) {
            updateResumeView(false);
        }
    }

    @Override
    public void onState(JSONObject snapshot) {
        if (!started || isDestroyed() || isFinishing() || leaving) return;
        String incoming = snapshot.optString("code");
        if (launching && code != null && !code.equals(incoming)) return;
        handler.removeCallbacks(retrySync);
        applySnapshot(snapshot);
    }

    @Override
    public void onKicked(String message) {
        if (isDestroyed() || isFinishing()) return;
        toast(message);
        closeRoom();
    }

    @Override
    public void onClosed(String message) {
        if (isDestroyed() || isFinishing()) return;
        toast(message);
        closeRoom();
    }

    @Override
    public void onFatalError(int statusCode, String message) {
        if (isDestroyed() || isFinishing()) return;
        toast(message);
        closeRoom();
    }

    private void applySnapshot(JSONObject snapshot) {
        checking = false;
        if (started) sync.receivedSnapshot();
        state = snapshot;
        code = snapshot.optString("code");
        editingZone = false;
        getSharedPreferences("room", MODE_PRIVATE).edit().putString(userId, code).apply();

        membersById.clear();
        JSONArray members = snapshot.optJSONArray("members");
        if (members != null) {
            for (int i = 0; i < members.length(); i++) {
                JSONObject m = members.optJSONObject(i);
                if (m != null) membersById.put(m.optString("id"), m);
            }
        }

        JSONObject settings = snapshot.optJSONObject("settings");
        if (settings != null) {
            int r = settings.optInt("radius", selectedRadius);
            if (r == 50 || r == 75 || r == 100) {
                selectedRadius = r;
                localRoom.zone.setMeters(selectedRadius);
            }
            lookupArea(settings.optDouble("lat"), settings.optDouble("lng"));
        }

        JSONObject game = snapshot.optJSONObject("game");
        if (game != null) {
            serverOffsetMs = game.optLong("now") - SystemClock.elapsedRealtime();
            hasServerClock = true;
            String roundId = snapshot.optString("roundId", "");
            if (!roundId.equals(roleCardRoundId)) {
                roleCardRoundId = roundId;
                roleCardOpened = false;
                roleCardDismissed = false;
                meetingEntered = false;
                voteSelectedId = null;
                voteSkipSelected = false;
                lastVoteSeenAt = 0;
                mapNeedsRecenter = true;
            }
            if (game.isNull("meeting")) {
                meetingEntered = false;
                voteSelectedId = null;
                voteSkipSelected = false;
            }
        } else {
            roleCardRoundId = null;
            closePuzzle();
        }

        renderState();
        updateKeepAlive();
        scheduleGpsTick();
    }

    private void send(String operation, JSONObject body) {
        handler.removeCallbacks(gpsTick);
        busy = true;
        launching = operation.equals("join") || operation.equals("create") || operation.equals("rematch");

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
            @Override
            public void onSuccess(JSONObject response) {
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
                    } else if (restoringSession) {
                        toast("Room sebelumnya sudah berakhir.");
                        closeRoom();
                        return;
                    } else if (screen() != Screen.DRAW && screen() != Screen.ZONE) {
                        show(Screen.DRAW, Motion.FADE);
                    }
                } else {
                    applySnapshot(response);
                }
                drainQueue();
            }

            @Override
            public void onFailure(int statusCode, String message) {
                if (isDestroyed() || isFinishing()) return;
                busy = launching = false;
                failed(operation, statusCode, message);
                if (!isFinishing() && started && socket.isConnected()) {
                    scheduleGpsTick();
                }
            }
        });
    }

    private void submit(String operation, JSONObject body) {
        if (leaving || launching || queued != null || !started) return;
        if ((operation.equals("start") || (operation.equals("ready") && body != null && body.optBoolean("ready")))
                && !ensureGpsReady()) {
            return;
        }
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
            return;
        }
        if ((operation.equals("current") || operation.equals("get")) && (statusCode == 0 || statusCode >= 500)) {
            handler.removeCallbacks(retrySync);
            handler.postDelayed(retrySync, 2_000L);
        }
        if (exit || (!operation.equals("get") && !operation.equals("current") && !operation.equals("action"))) {
            toast(message);
        }
    }

    private boolean ensureGpsReady() {
        if (!precise()) {
            askLocation();
            toast("Izinkan lokasi presisi untuk bermain.");
            return false;
        }
        if (fix != null) return true;
        toast("Menunggu sinyal GPS. Pastikan lokasi aktif.");
        return false;
    }

    // Penentuan layar referensi yang sesuai dengan snapshot server

    private void renderState() {
        if (state == null || editingZone) return;
        if (screen() == Screen.INVITE && state.isNull("game")) {
            LiveLobbyBinder.bindInvite(view(), state, areaName, this::shareRoomCode);
            return;
        }
        if (screen() == Screen.ZONE_MAP && !ended()) {
            refreshMapAndCurrentView();
            return;
        }
        Screen desired = desiredScreen();
        if (desired == screen()) {
            view().bind(data);
            refreshMapAndCurrentView();
        } else {
            show(desired, motionTo(desired));
        }
    }

    private Screen desiredScreen() {
        if (state == null) return Screen.DRAW;
        JSONObject settings = state.optJSONObject("settings");
        JSONObject game = state.optJSONObject("game");
        String mode = settings == null ? "classic" : settings.optString("mode", "classic");
        boolean impostor = "impostor".equals(mode);

        if (game == null) {
            if (impostor) return Screen.IMP_LOBBY;
            String hostId = state.optString("hostId", "");
            boolean isHost = userId.equals(hostId);
            JSONArray members = state.optJSONArray("members");
            int count = members == null ? 0 : members.length();
            boolean allReady = count >= 2;
            boolean myReady = false;
            if (members != null) {
                for (int i = 0; i < members.length(); i++) {
                    JSONObject m = members.optJSONObject(i);
                    if (m == null) continue;
                    boolean r = m.optBoolean("ready");
                    allReady &= r;
                    if (userId.equals(m.optString("id"))) myReady = r;
                }
            }
            if (isHost) return allReady ? Screen.READY : Screen.LOBBY;
            return myReady ? Screen.WAIT : Screen.GUEST;
        }

        JSONObject result = game.optJSONObject("result");
        if (result != null) {
            if (impostor) {
                String team = result.optString("team");
                String reason = result.optString("reason");
                if ("impostor".equals(team)) return Screen.IMP_WIN;
                return "voted".equals(reason) ? Screen.IMP_VOTED : Screen.CREW_WIN;
            }
            return "hunter".equals(result.optString("team")) ? Screen.SCORE : Screen.ESCAPED;
        }

        JSONObject self = game.optJSONObject("self");
        String role = self == null ? "runner" : self.optString("role", "runner");
        String myStatus = myPlayerStatus(game);
        long now = serverNow();

        // Impostor: buka kartu rahasia di awal ronde
        if (impostor) {
            if (!roleCardDismissed) {
                if (!roleCardOpened) return Screen.IMP_COVER;
                return "impostor".equals(role) ? Screen.IMP_ROLE : Screen.CREW_ROLE;
            }
            JSONObject meeting = game.optJSONObject("meeting");
            if (meeting != null) {
                if (!"active".equals(myStatus)) return Screen.VOTE_SENT;
                if (meeting.optBoolean("voted")) return Screen.VOTE_SENT;
                return meetingEntered ? Screen.VOTE : Screen.MEETING;
            }
            JSONObject lastVote = game.optJSONObject("lastVote");
            if (lastVote != null && lastVote.optLong("at") > lastVoteSeenAt
                    && now - lastVote.optLong("at") < 12_000L) {
                String outcome = lastVote.optString("outcome");
                if ("tie".equals(outcome)) return Screen.VOTE_TIE;
                if ("skip".equals(outcome)) return Screen.VOTE_SKIPPED;
            }
            if ("out".equals(myStatus) || "left".equals(myStatus)) return Screen.WATCH_END;
            if ("impostor".equals(role)) {
                if (now < game.optLong("huntAt")) return Screen.IMP_LOCK;
                if (now < self.optLong("tagReadyAt")) return Screen.IMP_REST;
                return Screen.IMP_HUNT;
            }
            JSONObject mission = game.optJSONObject("mission");
            boolean nearMission = mission != null && fix != null
                    && fix.distanceTo(LiveLocation.point(mission)) <= missionReachMeters();
            if ("ghost".equals(myStatus)) return nearMission ? Screen.SPIRIT_READY : Screen.SPIRIT_MAP;
            return nearMission ? Screen.CREW_READY : Screen.CREW_MAP;
        }

        // Mode kejar-kejaran (7 mode)
        if (now < game.optLong("startsAt")) {
            if ("hunter".equals(role)) return Screen.HUNTER;
            if ("vip".equals(role)) return Screen.VIP;
            return Screen.RUNNER;
        }
        if ("out".equals(myStatus) || "left".equals(myStatus)) {
            return Screen.WATCH_END;
        }
        if ("frozen".equals(myStatus)) {
            return Screen.THAW;
        }
        if (now < game.optLong("huntAt")) {
            return "hunter".equals(role) ? Screen.HOLD : Screen.RUN;
        }

        boolean isHunter = "hunter".equals(role);
        if (self != null && !self.isNull("outsideSince")) {
            return isHunter ? Screen.HUNTER_OUTSIDE : Screen.RUNNER_OUTSIDE;
        }
        if (self != null && !self.isNull("contact")) {
            return Screen.NEAR;
        }
        if (isHunter) {
            if (!"blackout".equals(mode) && self != null && !self.isNull("radarUntil")) return Screen.WAVE;
            if (!"blackout".equals(mode) && (self == null || self.optLong("radarReadyAt") <= now)) return Screen.HUNT;
            if (isNearZoneEdge(game)) return Screen.HUNTER_EDGE;
            if ("blackout".equals(mode)) return Screen.BLIND;
            return Screen.HIDDEN;
        }
        if (self != null && self.optBoolean("visible")) {
            return Screen.WARN;
        }
        if (isNearZoneEdge(game)) {
            return Screen.RUNNER_EDGE;
        }
        return Screen.FREE;
    }

    private static Motion motionTo(Screen next) {
        switch (next) {
            case LOBBY:
            case READY:
            case GUEST:
            case WAIT:
            case IMP_LOBBY:
                return Motion.UPDATE;
            case WAVE:
            case HIDDEN:
            case WARN:
                return Motion.NONE;
            case HUNTER:
            case RUNNER:
            case VIP:
            case IMP_COVER:
            case CREW_ROLE:
            case IMP_ROLE:
            case SCORE:
            case ESCAPED:
            case CREW_WIN:
            case IMP_WIN:
            case IMP_VOTED:
            case MEETING:
            case WATCH_END:
            case THAW:
                return Motion.REVEAL;
            default:
                return Motion.FADE;
        }
    }

    // Pemasangan & pembaruan layar referensi

    @Override
    protected void onShow(Screen screen, DesignLayout view, boolean resumed) {
        floatingPill = null;
        gpsResetPill = null;
        boolean mapScreen = LiveMapChrome.isMapScreen(screen);
        screenHost().setTransparentBackdrop(mapScreen);
        mapView.setMapVisible(mapScreen);

        if (mapScreen) {
            LiveMapChrome.stripStaticMap(view, screen);
            applyMapPadding(screen);
        }

        if (find(R.id.btn_kembali) != null) click(R.id.btn_kembali, () -> {
            if (!onBack(screen)) finish();
        });
        if (find(R.id.btn_keluar) != null) click(R.id.btn_keluar, this::confirmQuit);
        if (find(R.id.btn_lihat_zona) != null) {
            click(R.id.btn_lihat_zona, () -> {
                mapNeedsRecenter = true;
                showOver(Screen.ZONE_MAP, Motion.UP);
            });
        }
        if (!resumed) Effects.burst(view);

        switch (screen) {
            case DRAW:
                mapView.setOnPickCenter((lat, lng) -> {
                    pickedLat = lat;
                    pickedLng = lng;
                    userPickedCenter = true;
                    lookupArea(lat, lng);
                    refreshMapAndCurrentView();
                });
                bindRadius(R.id.btn_50_m, 50);
                bindRadius(R.id.btn_75_m, 75);
                bindRadius(R.id.btn_100_m, 100);
                if (find(R.id.btn_pusat_gps) != null) {
                    click(R.id.btn_pusat_gps, this::recenterToGps);
                }
                click(R.id.btn_tinjau_zona, this::reviewZone);
                mapNeedsRecenter = true;
                break;

            case ZONE:
                mapView.setOnPickCenter(null);
                click(R.id.btn_buka_lobi, this::confirmZoneAndOpenLobby);
                mapNeedsRecenter = true;
                break;

            case ZONE_MAP:
                mapView.setOnPickCenter(null);
                mapNeedsRecenter = true;
                break;

            case LOBBY:
            case READY:
                mapView.setOnPickCenter(null);
                click(R.id.btn_undangan, () -> showOver(Screen.INVITE, Motion.UP));
                click(R.id.btn_edit, this::openZoneEdit);
                if (screen == Screen.READY) {
                    click(R.id.btn_mulai_ronde, () -> submit("start", null));
                }
                break;

            case GUEST:
                mapView.setOnPickCenter(null);
                click(R.id.btn_saya_siap, () -> submit("ready", new JSONObject(Collections.singletonMap("ready", true))));
                break;

            case WAIT:
                mapView.setOnPickCenter(null);
                if (find(R.id.btn_batal_siap) != null) {
                    click(R.id.btn_batal_siap, () -> submit("ready", new JSONObject(Collections.singletonMap("ready", false))));
                }
                break;

            case IMP_LOBBY:
                mapView.setOnPickCenter(null);
                if (find(R.id.btn_undangan) != null) {
                    click(R.id.btn_undangan, () -> showOver(Screen.INVITE, Motion.UP));
                }
                click(R.id.btn_mulai_ronde, this::handleImpostorLobbyAction);
                break;

            case INVITE:
                mapView.setOnPickCenter(null);
                break;

            case HUNT:
                mapView.setOnPickCenter(null);
                click(R.id.btn_pakai_radar, () -> sendGameAction("radar", null));
                break;

            case IMP_COVER:
                click(R.id.btn_buka_kartu, () -> {
                    roleCardOpened = true;
                    renderState();
                });
                break;

            case CREW_ROLE:
            case IMP_ROLE:
                click(R.id.btn_sembunyikan_kartu, () -> {
                    roleCardDismissed = true;
                    mapNeedsRecenter = true;
                    renderState();
                });
                break;

            case IMP_LOCK:
                if (find(R.id.btn_buka_misi) != null) {
                    click(R.id.btn_buka_misi, this::openImpostorDecoyMission);
                }
                break;

            case IMP_HUNT:
                if (find(R.id.btn_ganti_target) != null) {
                    click(R.id.btn_ganti_target, () -> {
                        impostorTargetIndex++;
                        refreshMapAndCurrentView();
                    });
                }
                if (find(R.id.btn_tag_naya) != null) {
                    click(R.id.btn_tag_naya, this::triggerImpostorTag);
                }
                break;

            case CREW_READY:
            case SPIRIT_READY:
                click(R.id.btn_buka_misi, this::openActiveMission);
                break;

            case MEETING:
                click(R.id.btn_mulai_voting, () -> {
                    meetingEntered = true;
                    renderState();
                });
                break;

            case VOTE_TIE:
            case VOTE_SKIPPED:
                if (find(R.id.btn_lanjut_main) != null) {
                    click(R.id.btn_lanjut_main, this::acknowledgeVoteOutcome);
                }
                break;

            case SCORE:
            case ESCAPED:
                click(R.id.btn_main_lagi, () -> submit("rematch", null));
                click(R.id.btn_ke_beranda, this::closeRoom);
                break;

            case CREW_WIN:
            case IMP_WIN:
            case IMP_VOTED:
                click(R.id.btn_main_lagi, () -> submit("rematch", null));
                click(R.id.btn_kembali_ke_beranda, this::closeRoom);
                break;

            case RESUME:
                click(R.id.btn_masuk_lagi, () -> {
                    if (socket.isConnected()) {
                        if (state != null) renderState();
                        else syncState();
                    }
                });
                click(R.id.btn_tinggalkan_ronde, this::requestLeave);
                break;

            default:
                mapView.setOnPickCenter(null);
                break;
        }

        refreshMapAndCurrentView();
    }

    private void applyMapPadding(Screen screen) {
        view().post(() -> {
            if (isDestroyed() || isFinishing() || mapView == null) return;
            int topPx = Math.round(screenHost().screenY(LiveMapChrome.mapTopDesignY(screen)));
            int bottomLine = Math.round(screenHost().screenY(LiveMapChrome.mapBottomDesignY(screen)));
            int bottomPx = Math.max(0, mapView.getHeight() - bottomLine);
            mapView.setViewportPadding(topPx, bottomPx);
        });
    }

    private void refreshMapAndCurrentView() {
        Screen s = screen();
        if (s == null || view() == null) return;

        switch (s) {
            case DRAW:
                updateDrawView();
                return;
            case ZONE:
                updateZonePreviewView();
                return;
            case ZONE_MAP:
                updateInitialZoneOverlay();
                return;
            case LOBBY:
            case READY:
            case GUEST:
            case WAIT:
            case IMP_LOBBY:
                LiveLobbyBinder.bindLobby(view(), state, userId, areaName, this::confirmKick);
                return;
            case INVITE:
                LiveLobbyBinder.bindInvite(view(), state, areaName, this::shareRoomCode);
                return;
            case SCORE:
            case ESCAPED:
                LiveLobbyBinder.bindMatchResult(view(), state, userId, membersById);
                return;
            case CREW_WIN:
            case IMP_WIN:
            case IMP_VOTED:
                LiveLobbyBinder.bindImpostorResult(view(), state, userId, membersById);
                return;
            case RESUME:
                updateResumeView(socket != null && socket.isConnected());
                return;
            default:
                break;
        }

        if (state == null || state.isNull("game")) return;
        JSONObject game = state.optJSONObject("game");
        JSONObject self = game.optJSONObject("self");
        String role = self == null ? "runner" : self.optString("role", "runner");
        String myStatus = myPlayerStatus(game);

        // Tutup teka-teki misi jika keluar zona atau ronde/fase berubah
        if (puzzle != null) {
            JSONObject mission = game.optJSONObject("mission");
            boolean stillInArena = game.isNull("result") && game.isNull("meeting")
                    && !"out".equals(myStatus) && !"left".equals(myStatus);
            if (!stillInArena || mission == null
                    || (puzzle.id > 0 && mission.optInt("missionId") != puzzle.id && !"impostor".equals(role))
                    || (self != null && !self.isNull("outsideSince"))) {
                closePuzzle();
            } else {
                puzzle.updateTime(LiveLobbyBinder.formatMmSs(Math.max(0L, game.optLong("endsAt") - serverNow())));
            }
        }

        if (s == Screen.VOTE_SENT) {
            LiveLobbyBinder.bindSentVote(view(), game, membersById);
            return;
        }

        if (s == Screen.VOTE) {
            LiveLobbyBinder.bindVoting(view(), game, userId, membersById,
                    voteSelectedId, voteSkipSelected,
                    target -> {
                        if (target.equals(voteSelectedId)) voteSelectedId = null;
                        else {
                            voteSelectedId = target;
                            voteSkipSelected = false;
                        }
                        refreshMapAndCurrentView();
                    },
                    () -> {
                        voteSkipSelected = !voteSkipSelected;
                        if (voteSkipSelected) voteSelectedId = null;
                        refreshMapAndCurrentView();
                    },
                    () -> {
                        Object target = voteSkipSelected ? JSONObject.NULL : voteSelectedId;
                        sendGameAction("vote", target);
                    });
            return;
        }

        if (LiveMapChrome.isMapScreen(s)) {
            int tone = s == Screen.HUNTER_OUTSIDE || s == Screen.RUNNER_OUTSIDE ? LiveMapView.TONE_OUTSIDE
                    : s == Screen.HUNTER_EDGE || s == Screen.RUNNER_EDGE ? LiveMapView.TONE_EDGE
                    : s == Screen.HUNTER_INSIDE || s == Screen.RUNNER_INSIDE ? LiveMapView.TONE_INSIDE
                    : LiveMapView.TONE_NORMAL;
            String badgeRole = "ghost".equals(myStatus) ? "ghost" : role;
            mapView.renderMatch(game, membersById, fix, badgeRole, tone, mapNeedsRecenter);
            mapNeedsRecenter = false;
        }

        updateMatchHudAndBars(s, game);
        updateFloatingActionPill(s, game);
        if (s == Screen.WAVE) positionRadarSweep();
    }

    @Override
    protected void onTick(Screen screen, DesignLayout view, long now, long leftMs) {
        if (state == null || state.isNull("game")) return;
        JSONObject game = state.optJSONObject("game");
        Screen desired = desiredScreen();
        if (desired != screen && screen != Screen.ZONE_MAP && screen != Screen.RESUME) {
            renderState();
            return;
        }
        updateMatchHudAndBars(screen, game);
        if (screen == Screen.WAVE) positionRadarSweep();
    }

    private void updateDrawView() {
        double renderLat = pickedLat != null ? pickedLat : FALLBACK_LAT;
        double renderLng = pickedLng != null ? pickedLng : FALLBACK_LNG;
        String locLabel;
        if (pickedLat != null && pickedLng != null) {
            locLabel = areaName.isEmpty() ? getString(R.string.area_gps) : areaName;
            setText(R.id.petunjuk_zona, "Geser atau ketuk peta untuk pindah pusat zona.");
        } else {
            locLabel = getString(R.string.menunggu_gps);
            setText(R.id.petunjuk_zona, "Geser atau ketuk peta untuk pilih pusat zona.");
        }
        mapView.renderZoneEditor(renderLat, renderLng, selectedRadius, fix, mapNeedsRecenter);
        mapNeedsRecenter = false;

        boolean showReset = fix != null && pickedLat != null && pickedLng != null
                && fix.distanceTo(LiveLocation.of(pickedLat, pickedLng)) > 15f;
        updateGpsResetPill(showReset);

        setText(R.id.nama_lokasi, locLabel);
        view().bind(data);
        find(R.id.btn_50_m).setSelected(selectedRadius == 50);
        find(R.id.btn_75_m).setSelected(selectedRadius == 75);
        find(R.id.btn_100_m).setSelected(selectedRadius == 100);
    }

    private void updateGpsResetPill(boolean visible) {
        if (!visible) {
            if (gpsResetPill != null) gpsResetPill.setVisibility(View.GONE);
            return;
        }
        if (gpsResetPill == null || gpsResetPill.getParent() != view()) {
            TextView pill = new TextView(view().getContext());
            pill.setGravity(Gravity.CENTER);
            pill.setText("Ke lokasiku");
            pill.setContentDescription("Pusatkan zona ke lokasi GPS saat ini");
            pill.setTextColor(0xff154bad);
            pill.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            pill.setTypeface(getResources().getFont(R.font.nunito_sans_extrabold));
            pill.setMaxLines(1);
            pill.setElevation(view().dp(3));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(view().dp(19));
            bg.setColor(0xf8ffffff);
            bg.setStroke(Math.round(view().dp(1.5f)), 0xffbfd6fa);
            pill.setBackground(bg);
            pill.setOnClickListener(v -> recenterToGps());
            view().addAt(pill, -1, 248f, 514f, 122f, 38f);
            gpsResetPill = pill;
        }
        gpsResetPill.setVisibility(View.VISIBLE);
    }

    private void updateZonePreviewView() {
        double lat = pickedLat != null ? pickedLat : (fix != null ? fix.getLatitude() : -6.2);
        double lng = pickedLng != null ? pickedLng : (fix != null ? fix.getLongitude() : 106.8);
        String locLabel = areaName.isEmpty() ? getString(R.string.area_gps) : areaName;
        setText(R.id.nama_lokasi, locLabel);
        setText(R.id.judul_lokasi, locLabel);
        view().bind(data);
        mapView.renderZonePreview(lat, lng, selectedRadius, fix, false, mapNeedsRecenter);
        mapNeedsRecenter = false;
    }

    private void updateInitialZoneOverlay() {
        if (state == null) return;
        JSONObject settings = state.optJSONObject("settings");
        if (settings == null) return;
        String locLabel = areaName.isEmpty() ? getString(R.string.area_gps) : areaName;
        setText(R.id.nama_lokasi, locLabel);
        view().bind(data);
        mapView.renderZonePreview(
                settings.optDouble("lat"), settings.optDouble("lng"),
                settings.optInt("radius", 100), fix, true, mapNeedsRecenter);
        mapNeedsRecenter = false;
    }

    private void updateResumeView(boolean online) {
        setText(R.id.connection_status, getString(state == null
                ? R.string.room_connecting : online ? R.string.room_connected : R.string.koneksi_terputus));
        find(R.id.active_room_title).setVisibility(state == null ? View.INVISIBLE : View.VISIBLE);
        if (state != null) {
            setText(R.id.kode_room, state.optString("code", "—"));
            setText(R.id.nama_lokasi, areaName.isEmpty() ? getString(R.string.area_gps) : areaName);
        } else {
            setText(R.id.kode_room, code == null ? "—" : code);
            setText(R.id.nama_lokasi, getString(R.string.area_gps));
        }
        view().bind(data);
        if (state == null) {
            setText(R.id.info_koneksi, getString(R.string.room_checking));
        } else {
            setText(R.id.info_koneksi, getString(online
                    ? R.string.koneksi_kembali_lanjutkan_ronde_dengan_p
                    : R.string.connection_waiting));
        }
        View enterBtn = find(R.id.btn_masuk_lagi);
        TextView enterLabel = find(R.id.label_masuk_lagi);
        if (enterBtn != null && enterLabel != null) {
            NameForm.setReady(enterBtn, enterLabel, online && state != null);
        }
    }

    private void updateMatchHudAndBars(Screen s, JSONObject game) {
        long now = serverNow();
        long endsLeft = Math.max(0L, game.optLong("endsAt") - now);
        String clock = LiveLobbyBinder.formatMmSs(endsLeft);
        setText(R.id.waktu_tersisa, clock);
        setText(R.id.jam_ronde, clock);
        setText(R.id.jam_impostor, clock);

        // Hitung jumlah Runner aktif & total Runner dari counts server (akurat termasuk Infection).
        JSONArray players = game.optJSONArray("players");
        int totalRunners = 0, activeRunners = 0;
        JSONObject counts = game.optJSONObject("counts");
        if (counts != null) {
            activeRunners = Math.max(0, counts.optInt("runners", 0));
            totalRunners = Math.max(1, counts.optInt("totalRunners", 1));
        } else if (players != null) {
            int total = players.length();
            int hunters = 0;
            int activeCount = 0;
            for (int i = 0; i < total; i++) {
                JSONObject p = players.optJSONObject(i);
                if (p == null) continue;
                if ("hunter".equals(p.optString("role"))) hunters++;
                if ("active".equals(p.optString("status"))) activeCount++;
            }
            totalRunners = Math.max(1, total - Math.max(1, hunters));
            activeRunners = Math.max(0, Math.min(totalRunners, activeCount - Math.max(1, hunters)));
        }
        setText(R.id.jumlah_runner, activeRunners + " / " + totalRunners);

        // Impostor HUD counters
        JSONObject tasks = game.optJSONObject("tasks");
        if (tasks != null) {
            setText(R.id.tugas_tim, tasks.optInt("done") + " / " + tasks.optInt("total"));
            int ghostCount = 0;
            if (players != null) {
                for (int i = 0; i < players.length(); i++) {
                    JSONObject p = players.optJSONObject(i);
                    if (p != null && "ghost".equals(p.optString("status"))) ghostCount++;
                }
            }
            setText(R.id.tag_tim, ghostCount + " / 3");
        }

        JSONObject self = game.optJSONObject("self");
        switch (s) {
            case HUNTER:
            case RUNNER:
            case VIP: {
                long left = Math.max(0L, game.optLong("startsAt") - now);
                int sec = (int) Math.max(1, (left + 999L) / 1000L);
                TextView label = find(R.id.detik_mulai);
                String t = String.valueOf(sec);
                if (label != null && !t.contentEquals(label.getText())) {
                    label.setText(t);
                    Effects.pulse(label);
                }
                break;
            }
            case HOLD:
            case RUN: {
                long left = Math.max(0L, game.optLong("huntAt") - now);
                setText(R.id.hitung_mundur, LiveLobbyBinder.formatMmSs(left));
                setBar(R.id.sisa_persiapan, HOLD_BAR_WIDTH, left, ESCAPE_TOTAL_MS);
                break;
            }
            case WAVE: {
                long until = self == null ? now : self.optLong("radarUntil", now);
                long left = Math.max(0L, until - now);
                int sec = (int) Math.max(1, (left + 999L) / 1000L);
                setText(R.id.sisa_radar, getString(R.string.seconds_short, sec));
                setBar(R.id.laju_radar, BAR_WIDTH, left, RadarTimer.ACTIVE_MS);
                JSONArray pins = game.optJSONArray("radar");
                int seen = pins == null ? 0 : pins.length();
                setText(R.id.judul_dinamis, seen == 0 ? "Belum ada Runner terdeteksi"
                        : seen + " Runner terlihat");
                break;
            }
            case WARN: {
                // Server memancarkan visible=true selama 5 detik Radar aktif.
                setText(R.id.sisa_radar, "Aktif");
                break;
            }
            case HIDDEN: {
                long readyAt = self == null ? now : self.optLong("radarReadyAt", now);
                long left = Math.max(0L, readyAt - now);
                String formatted = LiveLobbyBinder.formatMmSs(left);
                setText(R.id.jeda_radar, formatted);
                setText(R.id.tombol_jeda_radar, getString(R.string.radar_wait, formatted));
                break;
            }
            case NEAR: {
                JSONObject contact = self == null ? null : self.optJSONObject("contact");
                if (contact != null) {
                    String tid = contact.optString("targetId");
                    long elapsed = Math.max(0L, now - contact.optLong("since"));
                    setText(R.id.judul_dinamis, memberName(tid) + " terdeteksi");
                    setBar(R.id.progres_tag, TAG_BAR_WIDTH, Math.min(2000L, elapsed), 2000L);
                }
                break;
            }
            case HUNTER_EDGE:
            case RUNNER_EDGE: {
                JSONObject zone = game.optJSONObject("zone");
                if (zone != null && fix != null) {
                    int margin = Math.max(1, Math.round((float) zone.optDouble("radius", 100)
                            - fix.distanceTo(LiveLocation.point(zone))));
                    setText(R.id.jarak_batas, margin + " m ke batas zona");
                }
                break;
            }
            case HUNTER_OUTSIDE:
            case RUNNER_OUTSIDE: {
                long since = self == null ? now : self.optLong("outsideSince", now);
                long left = Math.max(0L, OUTSIDE_LIMIT_MS - (now - since));
                setText(R.id.sisa_kembali, Clock.formatMs(left));
                setBar(R.id.waktu_kembali, BAR_WIDTH, left, OUTSIDE_LIMIT_MS);
                JSONObject zone = game.optJSONObject("zone");
                if (zone != null && fix != null) {
                    int over = Math.max(1, Math.round(fix.distanceTo(LiveLocation.point(zone))
                            - (float) zone.optDouble("radius", 100)));
                    setText(R.id.jarak_batas, over + " m di luar zona");
                }
                break;
            }
            case THAW:
                setText(R.id.status_tunggu, "Tunggu teman Runner mencairkanmu…");
                break;
            case WATCH_END:
                setText(R.id.judul_dinamis, "Ronde masih berlangsung");
                setText(R.id.status_tunggu, activeRunners + " Runner masih aktif");
                break;
            case IMP_LOCK: {
                long left = Math.max(0L, game.optLong("huntAt") - now);
                setText(R.id.sisa_kunci, getString(R.string.tag_locked, LiveLobbyBinder.formatMmSs(left)));
                break;
            }
            case IMP_REST: {
                long left = Math.max(0L, (self == null ? now : self.optLong("tagReadyAt", now)) - now);
                setText(R.id.sisa_kunci, getString(R.string.tag_locked, LiveLobbyBinder.formatMmSs(left)));
                break;
            }
            case IMP_HUNT:
                updateImpostorHuntCard(game);
                break;
            case CREW_MAP:
            case CREW_READY:
            case SPIRIT_MAP:
            case SPIRIT_READY:
                updateMissionHud(game);
                break;
            case MEETING: {
                JSONObject meeting = game.optJSONObject("meeting");
                if (meeting != null) {
                    String victimId = meeting.optString("victimId");
                    JSONObject vm = membersById.get(victimId);
                    ImageView av = find(R.id.avatar_korban);
                    if (av != null && vm != null) {
                        av.setImageResource(Player.avatar(Math.floorMod(vm.optInt("avatar", 1), 6)));
                    }
                    setText(R.id.laporan, memberName(victimId) + " kena tag · Sisa "
                            + LiveLobbyBinder.formatMmSs(Math.max(0L, meeting.optLong("until") - now)));
                }
                break;
            }
            case VOTE_TIE:
                LiveLobbyBinder.bindVoteOutcome(view(), game, membersById, true);
                break;
            case VOTE_SKIPPED:
                LiveLobbyBinder.bindVoteOutcome(view(), game, membersById, false);
                break;
            default:
                break;
        }
    }

    private void updateMissionHud(JSONObject game) {
        JSONObject mission = game.optJSONObject("mission");
        int done = game.optInt("done", 0);
        setText(R.id.urutan_misi, "MISI " + Math.min(5, done + 1) + " DARI 5");
        if (mission == null) return;
        int id = mission.optInt("missionId", 1);
        int clamped = Math.max(1, Math.min(MissionType.values().length, id));
        MissionType type = MissionType.values()[clamped - 1];
        ImageView titleImg = find(R.id.judul_misi);
        if (titleImg != null) {
            titleImg.setImageResource(type.title);
            titleImg.setContentDescription(getString(type.label));
        }
        int dist = fix == null ? -1 : Math.round(fix.distanceTo(LiveLocation.point(mission)));
        if (dist >= 0) {
            float reach = missionReachMeters();
            setText(R.id.info_pos, dist <= reach
                    ? "Kamu sudah sampai (" + dist + " m). Berhenti untuk main."
                    : "Dekati ikon misi (" + dist + " m lagi) hingga " + Math.round(reach) + " m.");
        }
    }

    private void updateImpostorHuntCard(JSONObject game) {
        List<String> targets = activeTargets(game, "active");
        if (targets.isEmpty()) return;
        String targetId = targets.get(Math.floorMod(impostorTargetIndex, targets.size()));
        JSONObject member = membersById.get(targetId);
        String name = memberName(targetId);
        setText(R.id.target_nama, name);
        setText(R.id.aksi, "Tag " + name);
        JSONObject settings = state == null ? null : state.optJSONObject("settings");
        String distText = settings == null ? "2" : settings.optString("tagDistance", "2");
        setText(R.id.target_jarak, distText + " m · 2 detik"
                + (targets.size() > 1 ? " · ketuk ganti" : ""));
        ImageView av = find(R.id.target_avatar);
        if (av != null && member != null) {
            av.setImageResource(Player.avatar(Math.floorMod(member.optInt("avatar", 1), 6)));
        }
    }

    /**
     * Menambahkan pil aksi mengambang bergaya CamiYoca tepat di atas panel bawah untuk aksi
     * multipemain langsung (Tag pemain, Cairkan teman, atau Laporkan kejadian).
     */
    private void updateFloatingActionPill(Screen s, JSONObject game) {
        JSONObject self = game.optJSONObject("self");
        if (self == null) {
            hideFloatingPill();
            return;
        }
        String role = self.optString("role");
        String myStatus = myPlayerStatus(game);
        JSONObject settings = state == null ? null : state.optJSONObject("settings");
        String mode = settings == null ? "classic" : settings.optString("mode", "classic");
        long now = serverNow();

        // 1. Laporkan kejadian di mode Impostor
        if (s == Screen.CREW_MAP || s == Screen.CREW_READY) {
            JSONArray reportable = game.optJSONArray("reportable");
            if (reportable != null && reportable.length() > 0) {
                String victimId = reportable.optString(0);
                showFloatingPill("Laporkan " + memberName(victimId), 0xffc52449,
                        () -> sendGameAction("report", victimId));
                return;
            }
            hideFloatingPill();
            return;
        }

        // 2. Tag untuk Hunter (di layar HUNT, WAVE, HIDDEN, BLIND)
        if ((s == Screen.HUNT || s == Screen.WAVE || s == Screen.HIDDEN || s == Screen.BLIND)
                && "hunter".equals(role) && "active".equals(myStatus)
                && self.isNull("contact") && now >= self.optLong("tagReadyAt")) {
            List<String> targets = activeTargets(game, "active");
            if (!targets.isEmpty()) {
                String label = targets.size() == 1 ? "Tag " + memberName(targets.get(0)) : "Tag Runner";
                showFloatingPill(label, 0xffc52449, () -> pickAndSendTarget(targets, "tag", "Pilih Runner untuk di-tag"));
                return;
            }
        }

        // 3. Cairkan teman untuk Runner pada Freeze Tag
        if (s == Screen.FREE && ("runner".equals(role) || "vip".equals(role))
                && "freeze".equals(mode) && "active".equals(myStatus) && self.isNull("contact")) {
            List<String> frozen = activeTargets(game, "frozen");
            if (!frozen.isEmpty()) {
                String label = frozen.size() == 1 ? "Cairkan " + memberName(frozen.get(0)) : "Cairkan teman";
                showFloatingPill(label, 0xff087451, () -> pickAndSendTarget(frozen, "thaw", "Pilih teman untuk dicairkan"));
                return;
            }
        }

        hideFloatingPill();
    }

    private void showFloatingPill(String text, int bgColor, Runnable onClick) {
        if (floatingPill == null || floatingPill.getParent() != view()) {
            TextView pill = new TextView(view().getContext());
            pill.setGravity(Gravity.CENTER);
            pill.setTextColor(Color.WHITE);
            pill.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f);
            pill.setTypeface(getResources().getFont(R.font.nunito_sans_extrabold));
            pill.setMaxLines(1);
            pill.setElevation(view().dp(4));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(view().dp(20));
            bg.setColor(bgColor);
            bg.setStroke(Math.round(view().dp(2)), Color.WHITE);
            pill.setBackground(bg);
            view().addAt(pill, -1, 105f, 566f, 180f, 40f);
            floatingPill = pill;
        } else {
            GradientDrawable bg = (GradientDrawable) floatingPill.getBackground();
            bg.setColor(bgColor);
        }
        floatingPill.setVisibility(View.VISIBLE);
        floatingPill.setText(text);
        floatingPill.setOnClickListener(v -> onClick.run());
    }

    private void hideFloatingPill() {
        if (floatingPill != null) floatingPill.setVisibility(View.GONE);
    }

    private void pickAndSendTarget(List<String> ids, String type, String title) {
        if (ids.size() == 1) {
            sendGameAction(type, ids.get(0));
            return;
        }
        String[] labels = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) labels[i] = memberName(ids.get(i));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (d, which) -> sendGameAction(type, ids.get(which)))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void positionRadarSweep() {
        if (screen() != Screen.WAVE || view() == null || mapView == null) return;
        RadarSweepView sweep = find(R.id.sapuan_radar);
        if (sweep == null) return;
        double lat, lng;
        if (fix != null) {
            lat = fix.getLatitude();
            lng = fix.getLongitude();
        } else if (state != null && !state.isNull("game")) {
            JSONObject zone = state.optJSONObject("game").optJSONObject("zone");
            if (zone == null) return;
            lat = zone.optDouble("lat");
            lng = zone.optDouble("lng");
        } else {
            return;
        }
        Point pt = mapView.project(lat, lng);
        if (pt == null) return;
        float dx = view().toDesignX(pt.x) - 94f;
        float dy = view().toDesignY(pt.y) - 94f;
        view().place(sweep, dx, dy, 188f, 188f);
    }

    // Aksi pengguna

    private void bindRadius(@IdRes int id, int meters) {
        click(id, () -> {
            selectedRadius = meters;
            localRoom.zone.setMeters(meters);
            mapNeedsRecenter = true;
            refreshMapAndCurrentView();
        });
    }

    private void recenterToGps() {
        if (!precise()) {
            askLocation();
            return;
        }
        if (fix == null) {
            toast("Menunggu sinyal GPS…");
            return;
        }
        pickedLat = fix.getLatitude();
        pickedLng = fix.getLongitude();
        userPickedCenter = false;
        lookupArea(pickedLat, pickedLng);
        mapNeedsRecenter = true;
        refreshMapAndCurrentView();
    }

    private void reviewZone() {
        if (pickedLat == null || pickedLng == null) {
            if (fix != null) {
                pickedLat = fix.getLatitude();
                pickedLng = fix.getLongitude();
                lookupArea(pickedLat, pickedLng);
            } else {
                if (!precise()) askLocation();
                toast("Geser atau ketuk peta untuk memilih pusat zona.");
                return;
            }
        }
        show(Screen.ZONE, Motion.FORWARD);
    }

    private void confirmZoneAndOpenLobby() {
        if (busy) return;
        if (pickedLat == null || pickedLng == null) {
            if (!ensureGpsReady()) return;
        }
        if (!socket.isConnected()) {
            toast("Menunggu koneksi server…");
            return;
        }
        double lat = pickedLat != null ? pickedLat : fix.getLatitude();
        double lng = pickedLng != null ? pickedLng : fix.getLongitude();
        JSONObject existing = editingZone && state != null ? state.optJSONObject("settings") : null;
        Map<String, Object> payload = new HashMap<>();
        payload.put("mode", currentModeKey());
        payload.put("radius", selectedRadius);
        payload.put("swap", existing != null ? existing.optBoolean("swap")
                : (!isImpostorMode() && localRoom.swapRoles));
        payload.put("tagDistance", existing != null ? existing.optDouble("tagDistance", 1.0)
                : (isImpostorMode() || localRoom.tagRange == TagRange.FAR ? 2
                        : localRoom.tagRange == TagRange.MID ? 1 : 0.3));
        payload.put("lat", lat);
        payload.put("lng", lng);

        if (editingZone && state != null) {
            submit("settings", new JSONObject(payload));
        } else {
            send("create", new JSONObject(payload));
        }
    }

    private void openZoneEdit() {
        if (state == null) return;
        JSONObject settings = state.optJSONObject("settings");
        if (settings != null) {
            pickedLat = settings.optDouble("lat");
            pickedLng = settings.optDouble("lng");
            userPickedCenter = true;
            selectedRadius = settings.optInt("radius", 100);
            localRoom.zone.setMeters(selectedRadius);
        }
        editingZone = true;
        show(Screen.DRAW, Motion.BACK);
    }

    private void handleImpostorLobbyAction() {
        if (state == null) return;
        String hostId = state.optString("hostId", "");
        boolean isHost = userId.equals(hostId);
        JSONArray members = state.optJSONArray("members");
        int total = members == null ? 0 : members.length();
        boolean allReady = total == 6;
        boolean mine = false;
        if (members != null) {
            for (int i = 0; i < members.length(); i++) {
                JSONObject m = members.optJSONObject(i);
                if (m == null) continue;
                allReady &= m.optBoolean("ready");
                if (userId.equals(m.optString("id"))) mine = m.optBoolean("ready");
            }
        }
        if (isHost) {
            if (allReady) submit("start", null);
            else showOver(Screen.INVITE, Motion.UP);
        } else {
            submit("ready", new JSONObject(Collections.singletonMap("ready", !mine)));
        }
    }

    private void confirmKick(String targetId, String targetName) {
        new AlertDialog.Builder(this)
                .setTitle("Keluarkan " + targetName + "?")
                .setMessage("Pemain ini akan dikeluarkan dari lobi.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Keluarkan", (d, w) -> submit("kick",
                        new JSONObject(Collections.singletonMap("targetId", targetId))))
                .show();
    }

    private void shareRoomCode() {
        if (code == null || code.isEmpty()) return;
        Intent share = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Gabung di CamiYoca dengan kode room " + code);
        startActivity(Intent.createChooser(share, "Undang teman"));
    }

    private void openActiveMission() {
        if (state == null || state.isNull("game") || puzzle != null) return;
        JSONObject game = state.optJSONObject("game");
        JSONObject mission = game.optJSONObject("mission");
        JSONObject self = game.optJSONObject("self");
        if (mission == null || self == null) return;
        int id = mission.optInt("missionId", 1);
        String remaining = LiveLobbyBinder.formatMmSs(Math.max(0L, game.optLong("endsAt") - serverNow()));
        LiveMission dialog = new LiveMission(this, id, self.optString("role"), myPlayerStatus(game),
                remaining, () -> sendGameAction("mission", id));
        puzzle = dialog;
        dialog.setOnDismissListener(d -> {
            if (puzzle == dialog) puzzle = null;
        });
        dialog.show();
    }

    private void openImpostorDecoyMission() {
        if (state == null || state.isNull("game") || puzzle != null) return;
        JSONObject game = state.optJSONObject("game");
        JSONObject mission = game.optJSONObject("mission");
        int id = mission == null ? 1 : mission.optInt("missionId", 1);
        int clamped = Math.max(1, Math.min(MissionType.values().length, id));
        String remaining = LiveLobbyBinder.formatMmSs(Math.max(0L, game.optLong("endsAt") - serverNow()));
        LiveMission dialog = new LiveMission(this, clamped, "impostor", "active", remaining, () -> {
            JSONObject latestGame = state == null ? null : state.optJSONObject("game");
            JSONObject latestMission = latestGame == null ? null : latestGame.optJSONObject("mission");
            boolean near = latestMission != null && fix != null
                    && fix.distanceTo(LiveLocation.point(latestMission)) <= missionReachMeters();
            if (near && latestMission.optInt("missionId", clamped) == clamped) {
                sendGameAction("mission", clamped);
            } else {
                toast("Misi pengalih selesai.");
            }
        });
        puzzle = dialog;
        dialog.setOnDismissListener(d -> {
            if (puzzle == dialog) puzzle = null;
        });
        dialog.show();
    }

    private void triggerImpostorTag() {
        if (state == null || state.isNull("game")) return;
        JSONObject game = state.optJSONObject("game");
        List<String> targets = activeTargets(game, "active");
        if (targets.isEmpty()) return;
        String targetId = targets.get(Math.floorMod(impostorTargetIndex, targets.size()));
        sendGameAction("tag", targetId);
    }

    private void acknowledgeVoteOutcome() {
        if (state != null && !state.isNull("game")) {
            JSONObject last = state.optJSONObject("game").optJSONObject("lastVote");
            if (last != null) lastVoteSeenAt = last.optLong("at");
        }
        renderState();
    }

    private void sendGameAction(String type, Object target) {
        try {
            JSONObject body = new JSONObject().put("type", type);
            if (target != null) body.put("mission".equals(type) ? "missionId" : "targetId", target);
            submit("action", body);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void confirmQuit() {
        if (launching || leaving) return;
        if (state == null) {
            finish();
            return;
        }
        if (ended()) {
            closeRoom();
            return;
        }
        DesignLayout sheet = openSheet(R.layout.sheet_quit);
        click(sheet, R.id.btn_lanjut_main, this::closeSheet);
        click(sheet, R.id.btn_keluar_ronde, () -> {
            closeSheet();
            requestLeave();
        });
    }

    private void requestLeave() {
        if (state == null) {
            closeRoom();
            return;
        }
        leaving = true;
        queued = null;
        if (!busy && socket.isConnected()) send("leave", null);
        else if (!socket.isConnected()) closeRoom();
    }

    @Override
    protected boolean onBack(Screen screen) {
        if (launching || leaving) return true;
        switch (screen) {
            case DRAW:
                if (editingZone && state != null) {
                    editingZone = false;
                    renderState();
                    return true;
                }
                return false;
            case ZONE:
                show(Screen.DRAW, Motion.BACK);
                return true;
            case INVITE:
            case ZONE_MAP:
                returnToHeld(Motion.DOWN);
                return true;
            case VOTE:
                meetingEntered = false;
                renderState();
                return true;
            case SCORE:
            case ESCAPED:
            case CREW_WIN:
            case IMP_WIN:
            case IMP_VOTED:
                closeRoom();
                return true;
            case RESUME:
                if (state == null) {
                    finish();
                    return true;
                }
                requestLeave();
                return true;
            default:
                confirmQuit();
                return true;
        }
    }

    // Utilitas

    private long serverNow() {
        return hasServerClock ? SystemClock.elapsedRealtime() + serverOffsetMs : System.currentTimeMillis();
    }

    private String myPlayerStatus(JSONObject game) {
        JSONArray players = game.optJSONArray("players");
        if (players == null) return "active";
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p != null && userId.equals(p.optString("id"))) return p.optString("status", "active");
        }
        return "active";
    }

    private float missionReachMeters() {
        float acc = fix != null && fix.hasAccuracy() ? fix.getAccuracy() : 0f;
        return LocationFilter.missionReachMeters(acc);
    }

    private List<String> activeTargets(JSONObject game, String requiredStatus) {
        List<String> out = new ArrayList<>();
        JSONArray players = game.optJSONArray("players");
        if (players == null) return out;
        Set<String> excluded = new HashSet<>();
        excluded.add(userId);
        JSONObject self = game.optJSONObject("self");
        if (self != null && "active".equals(requiredStatus)) {
            JSONArray allies = self.optJSONArray("allies");
            if (allies != null) {
                for (int i = 0; i < allies.length(); i++) excluded.add(allies.optString(i));
            }
        }
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p == null) continue;
            String id = p.optString("id");
            if (!excluded.contains(id) && requiredStatus.equals(p.optString("status"))) out.add(id);
        }
        return out;
    }

    private boolean isNearZoneEdge(JSONObject game) {
        if (fix == null || game == null) return false;
        JSONObject zone = game.optJSONObject("zone");
        if (zone == null) return false;
        double radius = zone.optDouble("radius", 100);
        float dist = fix.distanceTo(LiveLocation.point(zone));
        return dist <= radius && (radius - dist) <= 8.0;
    }

    private boolean isImpostorMode() {
        if (state != null && state.optJSONObject("settings") != null) {
            return "impostor".equals(state.optJSONObject("settings").optString("mode"));
        }
        return impostorIntent;
    }

    private String currentModeKey() {
        if (state != null && state.optJSONObject("settings") != null) {
            String serverMode = state.optJSONObject("settings").optString("mode", "");
            if (!serverMode.isEmpty()) return serverMode;
        }
        if (impostorIntent) return "impostor";
        switch (localRoom.mode) {
            case INFECTION: return "infection";
            case FREEZE_TAG: return "freeze";
            case CLOSING_NET: return "closing";
            case BATTLE_ROYALE: return "battle";
            case VIP_ESCORT: return "vip";
            case BLACKOUT: return "blackout";
            default: return "classic";
        }
    }

    private String memberName(String id) {
        JSONObject m = membersById.get(id);
        return m == null ? "Pemain" : m.optString("name", "Pemain");
    }

    private void lookupArea(double lat, double lng) {
        String key = LiveLocation.key(lat, lng);
        if (key.equals(areaLookupKey)) return;
        areaLookupKey = key;
        LiveLocation.lookupArea(getApplicationContext(), app().background(), lat, lng, label -> {
            if (isDestroyed() || isFinishing() || !key.equals(areaLookupKey)) return;
            areaName = label;
            refreshMapAndCurrentView();
        });
    }

    private void setBar(@IdRes int id, float maxWidth, long part, long whole) {
        View bar = find(id);
        if (bar != null && whole > 0) {
            float clamped = Math.max(0f, Math.min(maxWidth, maxWidth * part / (float) whole));
            view().setChildWidth(bar, clamped);
        }
    }

    private void closePuzzle() {
        if (puzzle != null) {
            puzzle.dismiss();
            puzzle = null;
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void forget() {
        getSharedPreferences("room", MODE_PRIVATE).edit().remove(userId).apply();
    }

    private void closeRoom() {
        forget();
        closePuzzle();
        stopLocation();
        stopKeepAlive();
        if (socket != null) socket.stop();
        setResult(RESULT_OK);
        finish();
    }

    private final class LiveData implements ScreenData {
        @Override
        public CharSequence text(String key) {
            switch (key) {
                case "mode":
                    if (state == null && screen() == Screen.RESUME) return "—";
                    return LiveLobbyBinder.modeLabel(LiveActivity.this, currentModeKey());
                case "radiusLabel":
                    return getString(R.string.radius_label, selectedRadius);
                case "tagRange": {
                    JSONObject settings = state == null ? null : state.optJSONObject("settings");
                    if (settings != null) {
                        double td = settings.optDouble("tagDistance", 1.0);
                        if (td <= 0.5) return getString(R.string.range_near);
                        if (td <= 1.5) return getString(R.string.range_mid);
                        return getString(R.string.range_far);
                    }
                    return getString(localRoom.tagRange.label);
                }
                case "lobbyName": {
                    Account a = app().session().account();
                    return a == null ? getString(R.string.you) : getString(R.string.you_suffix, a.name);
                }
                default:
                    return "";
            }
        }

        @Override
        public boolean flag(String key) {
            switch (key) {
                case "radius50":
                    return selectedRadius == 50;
                case "radius75":
                    return selectedRadius == 75;
                case "radius100":
                    return selectedRadius == 100;
                case "radarOn":
                    return !"blackout".equals(currentModeKey());
                case "radarOff":
                    return "blackout".equals(currentModeKey());
                case "zoneMoving": {
                    JSONObject game = state == null ? null : state.optJSONObject("game");
                    JSONObject zone = game == null ? null : game.optJSONObject("zone");
                    return zone != null && zone.optBoolean("moving");
                }
                case "zoneStill": {
                    JSONObject game = state == null ? null : state.optJSONObject("game");
                    JSONObject zone = game == null ? null : game.optJSONObject("zone");
                    return zone == null || !zone.optBoolean("moving");
                }
                default:
                    return false;
            }
        }

        @Override
        public int avatarOf(int player) {
            return Math.floorMod(player, 6);
        }
    }
}
