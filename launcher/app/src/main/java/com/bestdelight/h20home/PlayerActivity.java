package com.bestdelight.h20home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.util.List;

/** USBの動画を全画面でリピート再生する */
public class PlayerActivity extends Activity {
    static final String EXTRA_FROM_MOUNT = "from_mount";
    static final String EXTRA_MANUAL = "manual";          // 一覧から開いた（戻る → 一覧へ）
    static final String EXTRA_START_PATH = "start_path";  // この動画から再生
    private boolean manual = false;
    private String startPath = null;
    private static final int RETRY_MAX = 6;      // 挿した直後は読めないことがあるので再試行
    private static final long RETRY_MS = 1500;

    private VideoView video;
    private TextView message;
    private final Handler handler = new Handler();
    private List<File> playlist;
    private int index = 0;
    private int retries = 0;
    private int errorsInRow = 0;

    // ---- 見張り: 再生位置が進まなくなったら復帰させる ----
    private static final long WATCH_MS = 5000;
    private boolean userPaused = false;
    private int lastPos = -1;
    private int stallTicks = 0;   // 位置が進まなかった回数（5秒ごと）
    private int recoveries = 0;   // 連続で開き直した回数
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (playlist != null && !playlist.isEmpty() && !userPaused && message.getVisibility() != View.VISIBLE) {
                int pos = video.getCurrentPosition();
                if (pos == lastPos) stallTicks++; else { stallTicks = 0; recoveries = 0; }
                lastPos = pos;
                if (stallTicks >= 2) {          // 10秒止まっている
                    stallTicks = 0;
                    if (++recoveries >= 3) { recoveries = 0; load(); }  // 3回だめならUSBを読み直す
                    else play();                                          // 同じ動画を開き直す
                }
            }
            handler.postDelayed(this, WATCH_MS);
        }
    };

    private final BroadcastReceiver usbGone = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // USBが抜かれた → 少し待ってから読み直す（本体の動画があればそちらを再生、無ければホームへ）
            video.stopPlayback();
            showMessage("USBメモリが抜かれました");
            handler.postDelayed(new Runnable() { @Override public void run() { retries = RETRY_MAX; load(); } }, 3000);
        }
    };

    private boolean pendingReload = false;
    private final BroadcastReceiver cloudUpdated = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!i.getBooleanExtra("changed", false)) return;
            boolean playingInternal = playlist == null || playlist.isEmpty()
                    || UsbVideos.isInternal(playlist.get(0).getAbsolutePath());
            if (!playingInternal) return;                 // USB再生中は関係なし
            if (playlist == null || playlist.size() <= 1) { retries = 0; load(); } // 1本ループ中はすぐ切替
            else pendingReload = true;                    // 今の動画が終わったら新しい一覧へ
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);
        video = (VideoView) findViewById(R.id.video);
        message = (TextView) findViewById(R.id.message);

        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override public void onCompletion(MediaPlayer mp) { errorsInRow = 0; next(); }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                errorsInRow++;
                if (playlist != null && errorsInRow >= playlist.size()) {
                    showMessage("再生できる動画がありません\n（戻るボタンでホームへ）");
                } else {
                    handler.postDelayed(new Runnable() { @Override public void run() { next(); } }, 1000);
                }
                return true;
            }
        });

        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override public void onPrepared(MediaPlayer mp) {
                // 動画が1本だけなら、開き直さずにそのまま繰り返す（最も安定・継ぎ目なし）
                mp.setLooping(playlist != null && playlist.size() == 1);
            }
        });

        IntentFilter f = new IntentFilter(UsbReceiver.ACTION_USB_GONE);
        registerReceiver(usbGone, f);
        registerReceiver(cloudUpdated, new IntentFilter(CloudSync.ACTION_UPDATED));
        readExtras(getIntent());
        load();
        handler.postDelayed(watchdog, WATCH_MS);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readExtras(intent);
        retries = 0;
        load(); // 別のUSBに挿し替えた時など
    }

    private void readExtras(Intent i) {
        manual = i.getBooleanExtra(EXTRA_MANUAL, false);
        startPath = i.getStringExtra(EXTRA_START_PATH);
    }

    private int generation = 0;

    private void load() {
        final int gen = ++generation;
        int mode = UsbVideos.isInternal(startPath) ? UsbVideos.MODE_INTERNAL : UsbVideos.MODE_PLAYLIST;
        UsbVideos.findAsync(mode, new UsbVideos.Callback() {
            @Override public void done(List<File> files) {
                if (gen != generation || isFinishing()) return;
                onLoaded(files);
            }
        });
    }

    private void onLoaded(List<File> files) {
        playlist = files;
        if (playlist.isEmpty()) {
            if (retries++ < RETRY_MAX) {
                showMessage("USBメモリを読み込み中…");
                handler.postDelayed(new Runnable() { @Override public void run() { load(); } }, RETRY_MS);
            } else {
                closeToHome(false); // 動画が無いUSB
            }
            return;
        }
        index = 0;
        if (startPath != null) {
            for (int k = 0; k < playlist.size(); k++) {
                if (playlist.get(k).getAbsolutePath().equals(startPath)) { index = k; break; }
            }
            startPath = null; // 次に読み直す時は先頭から
        }
        errorsInRow = 0;
        play();
    }

    private void play() {
        message.setVisibility(View.GONE);
        userPaused = false;
        lastPos = -1;
        stallTicks = 0;
        File f = playlist.get(index);
        video.setVideoURI(Uri.fromFile(f));
        video.start();
    }

    private void next() {
        if (pendingReload) { pendingReload = false; retries = 0; load(); return; }
        if (playlist == null || playlist.isEmpty()) return;
        index = (index + 1) % playlist.size(); // 最後まで行ったら最初へ（リピート）
        if (!playlist.get(index).exists()) { load(); return; }
        play();
    }

    private void showMessage(String s) {
        message.setText(s);
        message.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                errorsInRow = 0; next(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                if (playlist != null && !playlist.isEmpty()) {
                    index = (index - 2 + playlist.size() * 2) % playlist.size();
                    errorsInRow = 0; next();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (video.isPlaying()) { video.pause(); userPaused = true; }
                else { video.start(); userPaused = false; }
                return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (manual) {
            // 一覧から開いた時は一覧に戻る（自動再生は止めておく）
            UsbVideos.setSuppressed(this, true);
            handler.removeCallbacksAndMessages(null);
            video.stopPlayback();
            finish();
            return;
        }
        closeToHome(true); // 戻る → ホームへ。USBを挿し直すまで自動再生しない
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        // ホームボタンで抜けた時も同じ扱い
        if (!isFinishing()) UsbVideos.setSuppressed(this, true);
    }

    private void closeToHome(boolean suppress) {
        // 次にUSBが挿されるまで自動再生しない（抜去・動画なし・戻る 共通）
        UsbVideos.setSuppressed(this, true);
        handler.removeCallbacksAndMessages(null);
        video.stopPlayback();
        if (!isFinishing()) {
            Intent home = new Intent(this, HomeActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            startActivity(home);
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(usbGone); } catch (IllegalArgumentException ignored) {}
        try { unregisterReceiver(cloudUpdated); } catch (IllegalArgumentException ignored) {}
        super.onDestroy();
    }
}
