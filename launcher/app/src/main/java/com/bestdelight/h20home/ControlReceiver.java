package com.bestdelight.h20home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** adb(shell) からの操作用。PLAY = USBの動画を最初から読み直して再生 */
public class ControlReceiver extends BroadcastReceiver {
    static final String ACTION_PLAY = "com.bestdelight.h20home.PLAY";
    static final String ACTION_SYNC = "com.bestdelight.h20home.SYNC";
    static final String ACTION_CLOUD_CONFIG = "com.bestdelight.h20home.CLOUD_CONFIG";

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (ACTION_CLOUD_CONFIG.equals(a)) {
            CloudSync.configure(c, intent.getStringExtra("folder"), intent.getStringExtra("key"));
            CloudSync.schedule(c);
            CloudSync.syncNow(c);
            return;
        }
        if (ACTION_SYNC.equals(a)) { CloudSync.syncNow(c); return; }
        if (!ACTION_PLAY.equals(a)) return;
        UsbVideos.setSuppressed(c, false);
        Intent p = new Intent(c, PlayerActivity.class);
        p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        c.startActivity(p); // 再生中なら onNewIntent で読み直し
    }
}
