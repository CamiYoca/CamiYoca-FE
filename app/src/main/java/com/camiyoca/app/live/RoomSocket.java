package com.camiyoca.app.live;

import android.os.Handler;
import android.os.Looper;

import com.camiyoca.app.account.OnlineAccount;

import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.socket.client.Ack;
import io.socket.client.IO;
import io.socket.client.Socket;
import okhttp3.OkHttpClient;

/** Klien Socket.IO berbasis WebSocket murni dengan autentikasi token Firebase terbaru. */
final class RoomSocket {
    private static final long RPC_TIMEOUT_MS = 10_000L;
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build();

    interface Listener {
        void onConnected();
        void onDisconnected(String message);
        void onState(JSONObject snapshot);
        void onKicked(String message);
        void onClosed(String message);
        void onFatalError(int status, String message);
    }

    interface Callback {
        void onSuccess(JSONObject data);
        void onFailure(int status, String message);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private Socket socket;
    private boolean active, connected, retriedAuth;
    private int generation, reconnectAttempts;
    private Runnable reconnectTask;

    RoomSocket(Listener listener) {
        this.listener = listener;
    }

    boolean isConnected() {
        return active && connected && socket != null && socket.connected();
    }

    void start() {
        active = true;
        reconnectAttempts = 0;
        retriedAuth = false;
        open(false);
    }

    void stop() {
        active = false;
        connected = false;
        generation++;
        cancelReconnect();
        teardown();
    }

    private void cancelReconnect() {
        if (reconnectTask != null) {
            main.removeCallbacks(reconnectTask);
            reconnectTask = null;
        }
    }

    private void teardown() {
        if (socket != null) {
            socket.off();
            socket.disconnect();
            socket.close();
            socket = null;
        }
    }

    private void open(boolean forceRefresh) {
        cancelReconnect();
        teardown();
        connected = false;
        final int gen = ++generation;
        OnlineAccount.idToken(forceRefresh).whenComplete((token, error) -> main.post(() -> {
            if (!active || gen != generation) return;
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                if (cause instanceof OnlineAccount.ApiException) {
                    OnlineAccount.ApiException api = (OnlineAccount.ApiException) cause;
                    if (api.status == 401) {
                        listener.onFatalError(401, api.getMessage());
                        return;
                    }
                }
                listener.onDisconnected("Menghubungkan ulang…");
                scheduleReconnect();
                return;
            }
            connectWithToken(token, gen);
        }));
    }

    private void connectWithToken(String token, int gen) {
        IO.Options options = IO.Options.builder()
                .setPath("/socket.io")
                .setTransports(new String[]{"websocket"})
                .setReconnection(false)
                .setTimeout(10_000)
                .setAuth(Collections.singletonMap("token", token))
                .build();
        options.webSocketFactory = HTTP;
        options.callFactory = HTTP;

        Socket next = IO.socket(URI.create(OnlineAccount.ORIGIN), options);
        socket = next;

        next.on(Socket.EVENT_CONNECT, args -> main.post(() -> {
            if (!active || gen != generation) return;
            connected = true;
            reconnectAttempts = 0;
            retriedAuth = false;
            listener.onConnected();
        }));

        next.on(Socket.EVENT_DISCONNECT, args -> main.post(() -> {
            if (!active || gen != generation) return;
            connected = false;
            listener.onDisconnected("Koneksi terputus. Menghubungkan ulang…");
            scheduleReconnect();
        }));

        next.on(Socket.EVENT_CONNECT_ERROR, args -> main.post(() -> {
            if (!active || gen != generation) return;
            connected = false;
            int status = 0;
            String message = "Koneksi terputus. Menghubungkan ulang…";
            if (args.length > 0 && args[0] instanceof JSONObject) {
                JSONObject err = (JSONObject) args[0];
                JSONObject data = err.optJSONObject("data");
                if (data != null) {
                    status = data.optInt("status", 0);
                    message = data.optString("message", message);
                } else if (!err.optString("message").isEmpty()) {
                    message = err.optString("message");
                }
            }
            if (status == 401) {
                if (!retriedAuth) {
                    retriedAuth = true;
                    open(true);
                    return;
                }
                listener.onFatalError(401, message);
                return;
            }
            if (status == 503) {
                listener.onDisconnected(message);
            } else {
                listener.onDisconnected("Koneksi terputus. Menghubungkan ulang…");
            }
            scheduleReconnect();
        }));

        next.on("room:state", args -> {
            if (args.length == 0 || !(args[0] instanceof JSONObject)) return;
            JSONObject snapshot = (JSONObject) args[0];
            main.post(() -> {
                if (!active || gen != generation) return;
                listener.onState(snapshot);
            });
        });

        next.on("room:kicked", args -> {
            String message = "Kamu dikeluarkan dari room.";
            if (args.length > 0 && args[0] instanceof JSONObject) {
                message = ((JSONObject) args[0]).optString("message", message);
            }
            final String text = message;
            main.post(() -> {
                if (!active || gen != generation) return;
                listener.onKicked(text);
            });
        });

        next.on("room:closed", args -> {
            String message = "Room ditutup karena tidak aktif.";
            if (args.length > 0 && args[0] instanceof JSONObject) {
                message = ((JSONObject) args[0]).optString("message", message);
            }
            final String text = message;
            main.post(() -> {
                if (!active || gen != generation) return;
                listener.onClosed(text);
            });
        });

        next.connect();
    }

    private void scheduleReconnect() {
        if (!active || reconnectTask != null) return;
        long delay = Math.min(5_000L, 1_000L * (1L << Math.min(reconnectAttempts, 2)));
        reconnectAttempts++;
        reconnectTask = () -> {
            reconnectTask = null;
            if (active) open(false);
        };
        main.postDelayed(reconnectTask, delay);
    }

    void call(String event, JSONObject payload, Callback callback) {
        if (!isConnected()) {
            main.post(() -> callback.onFailure(0, "Koneksi terputus. Periksa jaringanmu."));
            return;
        }
        final int gen = generation;
        final AtomicBoolean done = new AtomicBoolean(false);
        final Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) {
                callback.onFailure(0, "Permintaan ke server melampaui batas waktu.");
            }
        };
        main.postDelayed(timeout, RPC_TIMEOUT_MS);

        Ack ack = args -> main.post(() -> {
            main.removeCallbacks(timeout);
            if (!done.compareAndSet(false, true) || gen != generation) return;
            if (args.length == 0 || !(args[0] instanceof JSONObject)) {
                callback.onFailure(500, "Server belum dapat memproses permintaan.");
                return;
            }
            JSONObject response = (JSONObject) args[0];
            if (!response.optBoolean("ok")) {
                callback.onFailure(
                        response.optInt("status", 500),
                        response.optString("message", "Server belum dapat memproses permintaan."));
                return;
            }
            JSONObject data = response.optJSONObject("data");
            if (data == null) {
                callback.onFailure(500, "Respons server tidak valid.");
                return;
            }
            callback.onSuccess(data);
        });

        if (payload == null) socket.emit(event, ack);
        else socket.emit(event, payload, ack);
    }

    static JSONObject wrap(String code, String field, Object value) {
        try {
            JSONObject payload = new JSONObject().put("code", code);
            if (field != null) payload.put(field, value);
            return payload;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
