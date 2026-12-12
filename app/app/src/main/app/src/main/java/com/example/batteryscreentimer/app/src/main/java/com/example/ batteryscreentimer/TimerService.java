package com.example.batteryscreentimer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.IBinder;
import android.os.SystemClock;
import androidx.core.app.NotificationCompat;

public class TimerService extends Service {

    private static final String CHANNEL_ID = "ScreenTimerChannel";
    private SharedPreferences prefs;
    private boolean wasFullResetDone = false;

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) return;

            long now = SystemClock.elapsedRealtime();

            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                prefs.edit()
                    .putBoolean("is_screen_on", true)
                    .putLong("last_screen_on_ms", now)
                    .apply();

            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                boolean wasOn = prefs.getBoolean("is_screen_on", true);
                if (wasOn) {
                    long lastOn = prefs.getLong("last_screen_on_ms", now);
                    long accumulated = prefs.getLong("accumulated_ms", 0L);
                    long session = Math.max(0L, now - lastOn);
                    prefs.edit()
                        .putBoolean("is_screen_on", false)
                        .putLong("accumulated_ms", accumulated + session)
                        .apply();
                }

            } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int pct = (int) ((level / (float) scale) * 100);

                boolean isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                      status == BatteryManager.BATTERY_STATUS_FULL);

                // เมื่อแบตเตอรี่เต็ม 100% ให้รีเซ็ตเวลาเป็น 0 ทันที
                if (pct >= 100 && isCharging) {
                    if (!wasFullResetDone) {
                        prefs.edit()
                            .putLong("accumulated_ms", 0L)
                            .putLong("last_screen_on_ms", now)
                            .putInt("start_battery", 100)
                            .apply();
                        wasFullResetDone = true;
                        updateNotification("ชาร์จเต็ม 100% แล้ว — รีเซ็ตตัวจับเวลาใหม่เรียบร้อย");
                    }
                } else if (pct < 100) {
                    wasFullResetDone = false;
                }
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("ScreenTimerPrefs", MODE_PRIVATE);

        if (!prefs.contains("last_screen_on_ms")) {
            prefs.edit()
                .putLong("accumulated_ms", 0L)
                .putLong("last_screen_on_ms", SystemClock.elapsedRealtime())
                .putBoolean("is_screen_on", true)
                .apply();
        }

        createNotificationChannel();
        startForeground(1, buildNotification("กำลังนับเวลาเปิดหน้าจอและติดตามแบตเตอรี่..."));

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(systemReceiver, filter);
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "ตัวจับเวลาเปิดหน้าจอ",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("จับเวลาหน้าจอ & แบต")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(1, buildNotification(text));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        unregisterReceiver(systemReceiver);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
