package com.bestdelight.h20home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 起動時・時刻変更時に毎日の再起動を予約し直す */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) DailyReboot.record("起動完了");
        DailyReboot.schedule(c);
        CloudSync.schedule(c);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            UsbVideos.setSuppressed(c, false); // 再起動後は必ず自動再生に戻す
        }
    }
}
