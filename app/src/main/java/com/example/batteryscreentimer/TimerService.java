package com.example.batteryscreentimer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import androidx.core.app.NotificationCompat;

public class TimerService extends Service {

    private static final String CHANNEL_ID = "ScreenTimerChannel";
    private SharedPreferences prefs;
    private BroadcastReceiver eventReceiver;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("ScreenTimerPrefs", MODE_PRIVATE);
        createNotificationChannel();

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("จับเวลาหน้าจอ & แบตเตอรี่")
                .setContentText("กำลังติดตามเวลาเปิดหน้าจอและการใช้แบตเตอรี่")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setOngoing(true)
                .build();

        startForeground(1, notification);

        if (!prefs.contains("start_battery")) {
            prefs.edit().putInt("start_battery", getBatteryLevel()).apply();
        }
        if (!prefs.contains("last_screen_on_ms")) {
            prefs.edit()
                    .putLong("last_screen_on_ms", SystemClock.elapsedRealtime())
                    .putBoolean("is_screen_on", true)
                    .apply();
        }

        eventReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) return;
                String action = intent.getAction();
                long now = SystemClock.elapsedRealtime();

                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    prefs.edit()
                            .putLong("last_screen_on_ms", now)
                            .putBoolean("is_screen_on", true)
                            .apply();
                } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    boolean wasOn = prefs.getBoolean("is_screen_on", false);
                    long lastOn = prefs.getLong("last_screen_on_ms", now);
                    long acc = prefs.getLong("accumulated_ms", 0L);
                    if (wasOn && now >= lastOn) {
                        acc += (now - lastOn);
                    }
                    prefs.edit()
                            .putLong("accumulated_ms", acc)
                            .putBoolean("is_screen_on", false)
                            .apply();
                } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                    int level = getBatteryLevelFromIntent(intent);
                    if (level >= 100) {
                        boolean isScreenOn = prefs.getBoolean("is_screen_on", true);
                        prefs.edit()
                                .putLong("accumulated_ms", 0L)
                                .putLong("last_screen_on_ms", now)
                                .putBoolean("is_screen_on", isScreenOn)
                                .putInt("start_battery", 100)
                                .apply();
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(eventReceiver, filter);
    }

    private int getBatteryLevel() {
        IntentFilter iFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, iFilter);
        return getBatteryLevelFromIntent(batteryStatus);
    }

    private int getBatteryLevelFromIntent(Intent batteryStatus) {
        if (batteryStatus != null) {
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                return (int) ((level / (float) scale) * 100);
            }
        }
        return 100;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "บริการจับเวลาหน้าจอ",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (eventReceiver != null) {
            try {
                unregisterReceiver(eventReceiver);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
