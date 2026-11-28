package com.bestdelight.h20home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

/** シンプルなホーム画面。USBに動画があれば自動で再生画面へ */
public class HomeActivity extends Activity {
    private TextView wifi, usbChip;
    private final Handler handler = new Handler();

    private final BroadcastReceiver refresh = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // USBの状態が落ち着くまで少し待ってから表示更新
            final boolean cloudChanged = CloudSync.ACTION_UPDATED.equals(i.getAction()) && i.getBooleanExtra("changed", false);
            handler.postDelayed(new Runnable() { @Override public void run() { updateStatus(cloudChanged); } }, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_home);
        wifi = (TextView) findViewById(R.id.wifi);
        usbChip = (TextView) findViewById(R.id.usb_chip);

        bind(R.id.tile_browser, new String[] { "com.android.chrome", "com.android.browser" }, null);
        // 動画・写真 → 自作のUSB一覧（MediaCenterは一覧画面が壊れているため使わない）
        findViewById(R.id.tile_media).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HomeActivity.this, BrowserActivity.class)); }
        });
        bind(R.id.tile_files, new String[] { "com.android.rockchip", "com.android.documentsui" }, null);
        bind(R.id.btn_settings, new String[] { "com.android.tv.settings" }, Settings.ACTION_SETTINGS);

        View.OnFocusChangeListener zoom = new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                float s = has ? 1.06f : 1f;
                v.animate().scaleX(s).scaleY(s).setDuration(120).start();
            }
        };
        findViewById(R.id.tile_browser).setOnFocusChangeListener(zoom);
        findViewById(R.id.tile_media).setOnFocusChangeListener(zoom);
        findViewById(R.id.tile_files).setOnFocusChangeListener(zoom);

        usbChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                UsbVideos.setSuppressed(HomeActivity.this, false);
                startActivity(new Intent(HomeActivity.this, PlayerActivity.class));
            }
        });
        findViewById(R.id.tile_browser).requestFocus();
        DailyReboot.schedule(this);
        CloudSync.schedule(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter();
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        f.addAction(UsbReceiver.ACTION_USB_GONE);
        f.addAction(CloudSync.ACTION_UPDATED);
        registerReceiver(refresh, f);
        resumed = true;
        updateStatus(true);
    }

    private boolean resumed = false;

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(refresh); } catch (IllegalArgumentException ignored) {}
    }

    @Override
    public void onBackPressed() { /* ホームなので何もしない */ }

    private void updateStatus(final boolean mayAutoPlay) {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        if (ni != null && ni.isConnected()) {
            wifi.setText(ni.getType() == ConnectivityManager.TYPE_ETHERNET ? "有線LAN 接続中" : "Wi-Fi 接続中");
        } else {
            wifi.setText("ネット未接続");
        }
        String cloud = CloudSync.statusText(this);
        if (cloud.length() > 0) wifi.append("　・　" + cloud);

        UsbVideos.findAsync(UsbVideos.MODE_PLAYLIST, new UsbVideos.Callback() {
            @Override public void done(List<File> v) {
                if (!resumed) return;
                if (v.isEmpty()) {
                    usbChip.setVisibility(View.GONE);
                    return;
                }
                usbChip.setText("▶ 動画を再生（" + v.size() + "本）");
                usbChip.setVisibility(View.VISIBLE);
                // 起動時・ホームに戻った時: 戻るで止めていなければ自動再生
                if (mayAutoPlay && !UsbVideos.isSuppressed(HomeActivity.this)) {
                    startActivity(new Intent(HomeActivity.this, PlayerActivity.class));
                }
            }
        });
    }

    /** タイルにアプリ起動を割り当てる（最初に見つかったアプリを開く） */
    private void bind(int id, final String[] pkgs, final String fallbackAction) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                PackageManager pm = getPackageManager();
                for (String p : pkgs) {
                    Intent i = pm.getLaunchIntentForPackage(p);
                    if (i == null) i = pm.getLeanbackLaunchIntentForPackage(p);
                    if (i != null) { start(i); return; }
                }
                if (fallbackAction != null) { start(new Intent(fallbackAction)); return; }
                Toast.makeText(HomeActivity.this, "アプリが見つかりません", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void start(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "起動できません", Toast.LENGTH_SHORT).show();
        }
    }
}
