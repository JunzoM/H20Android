package com.bestdelight.h20home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** adb(shell) からの操作用。PLAY = USBの動画を最初から読み直して再生 */
public class ControlReceiver extends BroadcastReceiver {
    static final String ACTION_PLAY = "com.bestdelight.h20home.PLAY";

    @Override
    public void onReceive(Context c, Intent intent) {
        if (!ACTION_PLAY.equals(intent.getAction())) return;
        UsbVideos.setSuppressed(c, false);
        Intent p = new Intent(c, PlayerActivity.class);
        p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        c.startActivity(p); // 再生中なら onNewIntent で読み直し
    }
}
