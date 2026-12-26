package com.camiyoca.app.account;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialException;

import com.camiyoca.app.CamiYocaApp;
import com.camiyoca.app.R;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/** Firebase menangani autentikasi. Profil dan statistik bersumber dari API. */
public final class OnlineAccount {
    public static final String ORIGIN = "https://camiyoca-be.yanzz.dev";
    private static final String API = ORIGIN + "/api/v1";

    private static final Executor NETWORK = Executors.newFixedThreadPool(3);

    private OnlineAccount() {}

    static Task<AuthResult> google(Activity activity) {
        TaskCompletionSource<String> selection = new TaskCompletionSource<>();
        GetSignInWithGoogleOption option = new GetSignInWithGoogleOption.Builder(
                activity.getString(R.string.default_web_client_id)).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(option).build();
        CredentialManager.create(activity).getCredentialAsync(activity, request, null,
                activity.getMainExecutor(), new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(@NonNull GetCredentialResponse response) {
                        Credential credential = response.getCredential();
                        try {
                            if (!(credential instanceof CustomCredential)
                                    || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
                                throw new IllegalArgumentException("Kredensial bukan akun Google");
                            }
                            selection.setResult(GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken());
                        } catch (Exception error) {
                            selection.setException(error);
                        }
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException error) {
                        selection.setException(error);
                    }
                });
        return selection.getTask().onSuccessTask(token -> FirebaseAuth.getInstance()
                .signInWithCredential(GoogleAuthProvider.getCredential(token, null)));
    }

    public static void clearCredentials(Context context) {
        CredentialManager.create(context).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                null, context.getMainExecutor(), new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override public void onResult(Void unused) {}
                    @Override public void onError(@NonNull ClearCredentialException error) {
                        // Sesi Firebase sudah ditutup meski penyedia tidak mendukung pembersihan.
                    }
                });
    }

    public static final class ApiException extends IOException {
        public final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    /** Mengambil Firebase ID token terbaru untuk autentikasi REST maupun WebSocket. */
    public static CompletableFuture<String> idToken(boolean forceRefresh) {
        CompletableFuture<String> result = new CompletableFuture<>();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            result.completeExceptionally(new ApiException(401, "Silakan masuk dahulu."));
            return result;
        }
        user.getIdToken(forceRefresh).addOnCompleteListener(NETWORK, task -> {
            if (result.isCancelled()) return;
            try {
                if (!task.isSuccessful()) {
                    throw new IOException("Sesi belum dapat diperbarui. Periksa koneksi.");
                }
                String token = task.getResult().getToken();
                if (token == null || !current(user)) {
                    throw new ApiException(401, "Silakan masuk kembali.");
                }
                result.complete(token);
            } catch (Exception error) {
                result.completeExceptionally(error);
            }
        });
        return result;
    }

    /** Hasil selesai di utas jaringan. Pindahkan perubahan tampilan ke utas utama. */
    public static CompletableFuture<JSONObject> request(String method, String path, JSONObject body) {
        CompletableFuture<JSONObject> result = new CompletableFuture<>();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            result.completeExceptionally(new ApiException(401, "Silakan masuk dahulu."));
            return result;
        }
        String json = body == null ? null : body.toString();
        executeWithToken(user, method, path, json, false, result);
        return result;
    }

    private static void executeWithToken(FirebaseUser user, String method, String path, String json,
                                         boolean retried, CompletableFuture<JSONObject> result) {
        user.getIdToken(retried).addOnCompleteListener(NETWORK, task -> {
            if (result.isCancelled()) return;
            try {
                if (!task.isSuccessful()) {
                    throw new IOException("Sesi belum dapat diperbarui. Periksa koneksi.");
                }
                String token = task.getResult().getToken();
                if (token == null || !current(user)) throw new ApiException(401, "Silakan masuk kembali.");
                JSONObject data = exchange(method, path, json, token);
                if (!current(user)) throw new ApiException(401, "Sesi sudah berakhir.");
                result.complete(data);
            } catch (ApiException api) {
                if (api.status == 401 && !retried && current(user)) {
                    executeWithToken(user, method, path, json, true, result);
                    return;
                }
                result.completeExceptionally(api);
            } catch (Exception error) {
                result.completeExceptionally(error);
            }
        });
    }

    private static boolean current(FirebaseUser user) {
        FirebaseUser active = FirebaseAuth.getInstance().getCurrentUser();
        return active != null && active.getUid().equals(user.getUid());
    }

    private static JSONObject exchange(String method, String path, String json, String token)
            throws IOException {
        if (!path.startsWith("/")) throw new IllegalArgumentException("Path API harus diawali /");
        HttpsURLConnection connection = (HttpsURLConnection) new URL(API + path).openConnection();
        try {
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if (json != null) {
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            boolean ok = status / 100 == 2;
            String fallback = "Server belum dapat memproses permintaan.";
            InputStream stream = ok ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new ApiException(status, fallback);
            try (BufferedReader in = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                JSONObject response = new JSONObject(in.lines().collect(java.util.stream.Collectors.joining()));
                if (!ok || !response.optBoolean("success")) {
                    throw new ApiException(status, response.optString("message", fallback));
                }
                return response.getJSONObject("data");
            } catch (org.json.JSONException malformed) {
                throw new ApiException(status, fallback);
            }
        } finally {
            connection.disconnect();
        }
    }

    /** Nama null berarti sinkronisasi awal. Profil hanya disimpan setelah respons terverifikasi. */
    public static Task<String> sync(CamiYocaApp app, String name) {
        TaskCompletionSource<String> out = new TaskCompletionSource<>();
        JSONObject body = name == null ? null : new JSONObject(java.util.Collections.singletonMap("name", name));
        request(name == null ? "POST" : "PATCH", name == null ? "/auth/firebase" : "/me", body)
                .whenCompleteAsync((profile, error) -> {
                    try {
                        if (error != null) throw new IOException(error);
                        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                        String id = profile.optString("id", "").trim();
                        String email = profile.getString("email");
                        if (id.isEmpty() || profile.isNull("id") || user == null
                                || !email.equalsIgnoreCase(user.getEmail())) throw new IOException();
                        app.accounts().saveProfile(new Account(id, email, profile.getString("name"),
                                profile.getInt("played"), profile.getInt("wins"), profile.getInt("tags"), false));
                        out.setResult(email);
                    } catch (Exception failure) {
                        out.setException(failure);
                    }
                }, app.background());
        return out.getTask();
    }
}
