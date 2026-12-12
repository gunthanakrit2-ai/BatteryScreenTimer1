package com.example.batteryscreentimer;

import android.Manifest;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView tvTimer, tvBatteryUsed, tvCurrentBattery, tvStatus;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private final Runnable updateUiRunnable = new Runnable() {
        @Override
        public void run() {
            updateDisplay();
            uiHandler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("ScreenTimerPrefs", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(48, 48, 48, 48);
        root.setBackgroundColor(Color.parseColor("#121212"));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("เวลาเปิดหน้าจอ (Screen-On Time)");
        tvTitle.setTextColor(Color.parseColor("#BBBBBB"));
        tvTitle.setTextSize(18);
        tvTitle.setGravity(Gravity.CENTER);
        root.addView(tvTitle);

        tvTimer = new TextView(this);
        tvTimer.setText("00 ชม. 00 นาที 00 วิ");
        tvTimer.setTextColor(Color.parseColor("#00E676"));
        tvTimer.setTextSize(34);
        tvTimer.setTypeface(null, Typeface.BOLD);
        tvTimer.setGravity(Gravity.CENTER);
        tvTimer.setPadding(0, 24, 0, 48);
        root.addView(tvTimer);

        tvBatteryUsed = new TextView(this);
        tvBatteryUsed.setText("ใช้แบตเตอรี่ไป: 0%");
        tvBatteryUsed.setTextColor(Color.parseColor("#FFAB40"));
        tvBatteryUsed.setTextSize(24);
        tvBatteryUsed.setTypeface(null, Typeface.BOLD);
        tvBatteryUsed.setGravity(Gravity.CENTER);
        tvBatteryUsed.setPadding(0, 0, 0, 16);
        root.addView(tvBatteryUsed);

        tvCurrentBattery = new TextView(this);
        tvCurrentBattery.setText("แบตเตอรี่ปัจจุบัน: --%");
        tvCurrentBattery.setTextColor(Color.WHITE);
        tvCurrentBattery.setTextSize(16);
        tvCurrentBattery.setGravity(Gravity.CENTER);
        tvCurrentBattery.setPadding(0, 0, 0, 16);
        root.addView(tvCurrentBattery);

        tvStatus = new TextView(this);
        tvStatus.setText("สถานะ: กำลังทำงานเบื้องหลัง");
        tvStatus.setTextColor(Color.parseColor("#888888"));
        tvStatus.setTextSize(14);
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(0, 0, 0, 64);
        root.addView(tvStatus);

        Button btnReset = new Button(this);
        btnReset.setText("รีเซ็ตเวลาใหม่ด้วยตนเอง");
        btnReset.setBackgroundColor(Color.parseColor("#2C2C2C"));
        btnReset.setTextColor(Color.WHITE);
        btnReset.setPadding(32, 24, 32, 24);
        btnReset.setOnClickListener(v -> {
            int currentBat = getBatteryLevel();
            prefs.edit()
                .putLong("accumulated_ms", 0L)
                .putLong("last_screen_on_ms", SystemClock.elapsedRealtime())
                .putBoolean("is_screen_on", true)
                .putInt("start_battery", currentBat)
                .apply();
            updateDisplay();
        });
        root.addView(btnReset);

        setContentView(root);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private void startTimerServiceSafely() {
        try {
            Intent serviceIntent = new Intent(this, TimerService.class);
            ContextCompat.startForegroundService(this, serviceIntent);
            tvStatus.setText("สถานะ: กำลังทำงานเบื้องหลัง");
        } catch (Exception e) {
            tvStatus.setText("สถานะ: รอสิทธิ์บริการเบื้องหลัง");
        }
    }

    private int getBatteryLevel() {
        IntentFilter iFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, iFilter);
        if (batteryStatus != null) {
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                return (int) ((level / (float) scale) * 100);
            }
        }
        return 100;
    }

    private void updateDisplay() {
        long accumulated = prefs.getLong("accumulated_ms", 0L);
        boolean isScreenOn = prefs.getBoolean("is_screen_on", true);
        long lastOn = prefs.getLong("last_screen_on_ms", SystemClock.elapsedRealtime());

        long totalMs = accumulated;
        if (isScreenOn) {
            totalMs += Math.max(0L, SystemClock.elapsedRealtime() - lastOn);
        }

        long totalSeconds = totalMs / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        tvTimer.setText(String.format(Locale.getDefault(), "%02d ชม. %02d นาที %02d วิ", hours, minutes, seconds));

        int currentBat = getBatteryLevel();
        if (!prefs.contains("start_battery")) {
            prefs.edit().putInt("start_battery", currentBat).apply();
        }
        int startBat = prefs.getInt("start_battery", currentBat);

        int usedBat = Math.max(0, startBat - currentBat);
        tvBatteryUsed.setText("ใช้แบตเตอรี่ไป: " + usedBat + "%");
        tvCurrentBattery.setText("แบตปัจจุบัน: " + currentBat + "% (เริ่มนับที่ " + startBat + "%)");
    }

    @Override
    protected void onResume() {
        super.onResume();
        startTimerServiceSafely();
        uiHandler.post(updateUiRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(updateUiRunnable);
    }
}
