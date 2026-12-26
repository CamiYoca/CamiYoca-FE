package com.camiyoca.app.live;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.camiyoca.app.R;

/**
 * Menjaga pengiriman GPS dan koneksi WebSocket tetap hidup singkat saat pemain
 * mengunci layar atau berpindah aplikasi di tengah ronde aktif.
 */
public final class MatchKeepAliveService extends Service {
    private static final String CHANNEL_ID = "camiyoca_round";
    private static final int NOTIFICATION_ID = 4102;

    public static boolean start(Context context) {
        try {
            Intent intent = new Intent(context, MatchKeepAliveService.class);
            context.startForegroundService(intent);
            return true;
        } catch (SecurityException | IllegalStateException ignored) {
            return false;
        }
    }

    public static void stop(Context context) {
        try {
            context.stopService(new Intent(context, MatchKeepAliveService.class));
        } catch (IllegalStateException ignored) {
            // Layanan sudah berhenti.
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureChannel();
        Intent resume = new Intent(this, LiveActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(
                this, 0, resume, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Ronde aktif · GPS tetap terhubung")
                .setOngoing(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(tap)
                .build();
        try {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } catch (SecurityException | IllegalStateException ignored) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_NOT_STICKY;
    }

    private void ensureChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Ronde aktif", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        channel.setSound(null, null);
        manager.createNotificationChannel(channel);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
