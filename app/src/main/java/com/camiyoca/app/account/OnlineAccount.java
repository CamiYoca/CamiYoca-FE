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

import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

/** Firebase menangani autentikasi. Profil dan statistik bersumber dari API. */
public final class OnlineAccount {
    private static final String API = "https://camiyoca-be.yanzz.dev/api/v1";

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

    /** Nama kosong berarti sinkronisasi awal. Token hanya dipakai untuk satu permintaan. */
    public static Task<String> sync(CamiYocaApp app, String name) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return com.google.android.gms.tasks.Tasks.forException(new IOException());
        return user.getIdToken(false).continueWith(app.background(), tokenTask -> {
            String token = tokenTask.getResult().getToken();
            if (token == null) throw new IOException();
            HttpsURLConnection connection = (HttpsURLConnection) new URL(
                    API + (name == null ? "/auth/firebase" : "/me")).openConnection();
            try {
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod(name == null ? "POST" : "PATCH");
                connection.setRequestProperty("Authorization", "Bearer " + token);
                if (name != null) {
                    connection.setRequestProperty("Content-Type", "application/json");
                    connection.setDoOutput(true);
                    try (OutputStream out = connection.getOutputStream()) {
                        out.write(new JSONObject().put("name", name).toString().getBytes(StandardCharsets.UTF_8));
                    }
                }
                if (connection.getResponseCode() / 100 != 2) throw new IOException();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(
                        connection.getInputStream(), StandardCharsets.UTF_8))) {
                    JSONObject result = new JSONObject(in.lines().collect(java.util.stream.Collectors.joining()));
                    if (!result.getBoolean("success")) throw new IOException();
                    JSONObject profile = result.getJSONObject("data");
                    String email = profile.getString("email");
                    if (!email.equalsIgnoreCase(user.getEmail())) throw new IOException();
                    app.accounts().saveProfile(new Account(email, profile.getString("name"),
                            profile.getInt("played"), profile.getInt("wins"), profile.getInt("tags"), false));
                    return email;
                }
            } finally {
                connection.disconnect();
            }
        });
    }
}
